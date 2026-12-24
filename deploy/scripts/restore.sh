#!/bin/bash
# 用药安全平台数据库恢复（DEC-076：支持 AES-256 加密备份 .sql.gz.enc，兼容旧明文 .sql.gz）。
# 演练模式（默认）：恢复到独立库 allergy_llm_restore_test，核对行数后自动删除，不碰生产库。
#   ./restore.sh <backup.sql.gz.enc>
# 生产恢复（危险，需显式确认）：
#   ./restore.sh <backup.sql.gz.enc> --production --yes-i-know
# 生产恢复会先自动备份当前库，再整库覆盖恢复。
set -euo pipefail

APP_DIR=/opt/yaoanjian
FILE="${1:-}"
MODE="${2:-drill}"
CONFIRM="${3:-}"

if [ -z "$FILE" ] || [ ! -f "$FILE" ]; then
    echo "usage: $0 <backup.sql.gz.enc|backup.sql.gz> [--production --yes-i-know]" >&2
    exit 1
fi

cd "$APP_DIR"
set -a; . "$APP_DIR/.env"; set +a

PLAIN="$FILE"
TMP_DEC=""
if [[ "$FILE" == *.enc ]]; then
    if [ -z "${BACKUP_PASSPHRASE:-}" ]; then
        echo "BACKUP_PASSPHRASE 未配置，无法解密备份" >&2
        exit 1
    fi
    TMP_DEC=$(mktemp /tmp/yaj_restore_XXXXXX.sql.gz)
    trap 'rm -f "$TMP_DEC"' EXIT
    openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 \
        -pass env:BACKUP_PASSPHRASE -in "$FILE" -out "$TMP_DEC"
    PLAIN="$TMP_DEC"
fi

mysql_exec() {
    # 直接透传参数，避免 sh -c 字符串拼接破坏引号；口令取自宿主 .env 的 DB_ROOT_PASSWORD
    docker compose -f docker-compose.prod.yml exec -T mysql \
        mysql -uroot -p"$DB_ROOT_PASSWORD" "$@"
}

if [ "$MODE" = "--production" ]; then
    if [ "$CONFIRM" != "--yes-i-know" ]; then
        echo "production restore requires: --production --yes-i-know" >&2
        exit 1
    fi
    echo "[restore] backing up current production DB first"
    "$APP_DIR/scripts/backup.sh"
    echo "[restore] restoring into allergy_llm (production)"
    gunzip < "$PLAIN" | mysql_exec allergy_llm
    echo "[restore] production restore done; verify with healthcheck.sh"
    exit 0
fi

# 演练：独立测试库
TEST_DB=allergy_llm_restore_test
echo "[drill] creating $TEST_DB"
mysql_exec -e "DROP DATABASE IF EXISTS $TEST_DB; CREATE DATABASE $TEST_DB CHARACTER SET utf8mb4;"
gunzip < "$PLAIN" | mysql_exec "$TEST_DB"

echo "[drill] row counts (restore_test vs production):"
DRILL_OK=1
for t in drug ingredient allergen ingredient_allergen knowledge_reaction ai_rag_document ai_rag_chunk sys_user; do
    R=$(mysql_exec -N -e "SELECT COUNT(*) FROM $TEST_DB.$t")
    P=$(mysql_exec -N -e "SELECT COUNT(*) FROM allergy_llm.$t")
    echo "  $t: restored=$R production=$P"
    if [ "$R" != "$P" ]; then DRILL_OK=0; fi
    if [ "$t" = "drug" ] && [ "$R" -lt 1 ]; then DRILL_OK=0; fi
done

TABLES=$(mysql_exec -N -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$TEST_DB'")
echo "[drill] restored table count: $TABLES (expect 40)"
if [ "$TABLES" -lt 38 ]; then
    DRILL_OK=0
fi
if [ "$DRILL_OK" != "1" ]; then
    echo "[drill] FAILED: row counts mismatch or table count too low" >&2
    mysql_exec -e "DROP DATABASE $TEST_DB"
    exit 1
fi
mysql_exec -e "DROP DATABASE $TEST_DB"
echo "[drill] test database dropped; drill PASSED"

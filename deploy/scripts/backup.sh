#!/bin/bash
# 用药安全平台数据库每日备份：mysqldump --single-transaction + gzip + AES-256 加密（DEC-076）
# 加密口令仅存服务器 .env 的 BACKUP_PASSPHRASE（600），不入仓库；备份文件仅存密文。
# 保留策略：最近 7 份每日备份 + 最近 4 份每周日备份；日志追加写入 backup.log
set -euo pipefail

APP_DIR=/opt/yaoanjian
BACKUP_DIR="$APP_DIR/backups"
LOG="$BACKUP_DIR/backup.log"
STAMP=$(date +%Y%m%d_%H%M%S)
FILE="$BACKUP_DIR/allergy_llm_${STAMP}.sql.gz"

mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"
cd "$APP_DIR"
set -a; . "$APP_DIR/.env"; set +a

if [ -z "${BACKUP_PASSPHRASE:-}" ] || [ "${BACKUP_PASSPHRASE:-}" = "change-me-backup-passphrase" ]; then
    echo "BACKUP_PASSPHRASE 未配置（服务器 .env），拒绝产生明文备份" >&2
    exit 1
fi

echo "[$(date '+%F %T')] backup start -> $FILE.enc" >> "$LOG"
if docker compose -f docker-compose.prod.yml exec -T mysql \
    sh -c 'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines --triggers allergy_llm' \
    | gzip > "$FILE"; then
    openssl enc -aes-256-cbc -pbkdf2 -iter 200000 -salt \
        -pass env:BACKUP_PASSPHRASE -in "$FILE" -out "$FILE.enc"
    rm -f "$FILE"
    chmod 600 "$FILE.enc"
    SIZE=$(stat -c %s "$FILE.enc")
    echo "[$(date '+%F %T')] backup ok size=${SIZE}B (encrypted)" >> "$LOG"
else
    rm -f "$FILE"
    echo "[$(date '+%F %T')] backup FAILED" >> "$LOG"
    exit 1
fi

# 周日额外保留一份 weekly
if [ "$(date +%u)" = "7" ]; then
    cp "$FILE.enc" "$BACKUP_DIR/weekly_allergy_llm_${STAMP}.sql.gz.enc"
    chmod 600 "$BACKUP_DIR/weekly_allergy_llm_${STAMP}.sql.gz.enc"
fi

# 保留最近 7 份 daily、4 份 weekly（pipefail 下 ls 无匹配返回 2 会误判失败，|| true 兜底）
ls -1t "$BACKUP_DIR"/allergy_llm_*.sql.gz.enc 2>/dev/null | tail -n +8 | xargs -r rm -f || true
ls -1t "$BACKUP_DIR"/weekly_allergy_llm_*.sql.gz.enc 2>/dev/null | tail -n +5 | xargs -r rm -f || true
echo "[$(date '+%F %T')] retention applied" >> "$LOG"

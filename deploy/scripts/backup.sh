#!/bin/bash
# 药安鉴数据库每日备份：mysqldump --single-transaction + gzip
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

echo "[$(date '+%F %T')] backup start -> $FILE" >> "$LOG"
if docker compose -f docker-compose.prod.yml exec -T mysql \
    sh -c 'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines --triggers allergy_llm' \
    | gzip > "$FILE"; then
    chmod 600 "$FILE"
    SIZE=$(stat -c %s "$FILE")
    echo "[$(date '+%F %T')] backup ok size=${SIZE}B" >> "$LOG"
else
    rm -f "$FILE"
    echo "[$(date '+%F %T')] backup FAILED" >> "$LOG"
    exit 1
fi

# 周日额外保留一份 weekly
if [ "$(date +%u)" = "7" ]; then
    cp "$FILE" "$BACKUP_DIR/weekly_allergy_llm_${STAMP}.sql.gz"
    chmod 600 "$BACKUP_DIR/weekly_allergy_llm_${STAMP}.sql.gz"
fi

# 保留最近 7 份 daily、4 份 weekly
ls -1t "$BACKUP_DIR"/allergy_llm_*.sql.gz 2>/dev/null | tail -n +8 | xargs -r rm -f
ls -1t "$BACKUP_DIR"/weekly_allergy_llm_*.sql.gz 2>/dev/null | tail -n +5 | xargs -r rm -f
echo "[$(date '+%F %T')] retention applied" >> "$LOG"

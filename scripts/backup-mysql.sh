#!/usr/bin/env bash
# MySQL 自动备份脚本 —— 配合 crontab 或 systemd timer 每日/每周执行
# 在 docker-compose 部署时使用；裸机部署时改 mysqldump 连接参数
#
# 用法：
#   ./scripts/backup-mysql.sh          # 全量备份，保留 7 天
#   ./scripts/backup-mysql.sh 14       # 保留指定天数
#
# 建议 crontab（每天凌晨 2:00）：
#   0 2 * * * /opt/sdu/scripts/backup-mysql.sh >> /var/log/sdu-backup.log 2>&1

set -euo pipefail

RETENTION_DAYS="${1:-7}"
BACKUP_DIR="${BACKUP_DIR:-./backups}"
CONTAINER="${MYSQL_CONTAINER:-sdu-assistant-mysql}"
DB_NAME="${DB_NAME:-sdu_assistant}"
DB_USER="${DB_USER:-sdu}"
DB_PASS="${DB_PASS:-${DB_PASSWORD:-sdu_dev_2026}}"
TIMESTAMP="$(date +%Y%m%d_%H%M%S)"
ARCHIVE="${BACKUP_DIR}/${DB_NAME}_${TIMESTAMP}.sql.gz"

mkdir -p "$BACKUP_DIR"

echo "[$(date)] 开始备份 ${DB_NAME} → ${ARCHIVE}"
docker exec "${CONTAINER}" sh -c \
  "exec mysqldump -u${DB_USER} -p'${DB_PASS}' --single-transaction --routines --triggers ${DB_NAME}" \
  | gzip > "$ARCHIVE"
echo "[$(date)] 备份完成，大小 $(du -h "$ARCHIVE" | cut -f1)"

echo "[$(date)] 清理 ${RETENTION_DAYS} 天前的备份…"
find "$BACKUP_DIR" -name "${DB_NAME}_*.sql.gz" -mtime +"${RETENTION_DAYS}" -delete
echo "[$(date)] 清理完成"

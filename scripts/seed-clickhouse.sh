#!/usr/bin/env bash
# 生成 100 万条合成事件到 ClickHouse。
# 密码从 clickhouse 容器环境变量读取，不落盘、不打印。
set -euo pipefail

cd "$(dirname "$0")/.."

docker compose exec -T clickhouse sh -c \
  'clickhouse-client --user youwu --password "$CLICKHOUSE_PASSWORD" --multiquery' \
  < scripts/seed-clickhouse.sql

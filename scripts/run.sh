#!/usr/bin/env bash
# 本地一键启动：后端 + 演示数据 + 前端
set -e
cd "$(dirname "$0")/.."

if ! pg_isready -h 127.0.0.1 -p 5432 >/dev/null 2>&1; then
  echo "PostgreSQL 未启动，请先启动（sudo systemctl start postgresql）"
  exit 1
fi

(cd server && mvn -q -DskipTests package)
nohup java -jar server/target/pipewise-server-0.1.0.jar > /tmp/pipewise-server.log 2>&1 &
echo "后端启动中，日志 /tmp/pipewise-server.log"

for i in $(seq 1 60); do
  sleep 2
  if curl -sf http://127.0.0.1:18081/api/v2/me >/dev/null; then break; fi
done

python3 scripts/seed.py || true

cd web
[ -d node_modules ] || npm install --include=dev
nohup npm run dev -- --host 127.0.0.1 --port 5173 > /tmp/pipewise-web.log 2>&1 &
echo "打开 http://127.0.0.1:5173/"

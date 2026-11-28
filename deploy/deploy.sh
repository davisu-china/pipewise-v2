#!/usr/bin/env bash
# 单机部署：构建 → 安装到 /opt/pipewise-v2 → 重启两个 systemd 服务
set -e
cd "$(dirname "$0")/.."

echo "== 构建后端"
(cd server && mvn -q -DskipTests package)
echo "== 构建前端"
(cd web && [ -d node_modules ] || npm install --include=dev; npm run build)

sudo mkdir -p /opt/pipewise-v2/web
sudo cp server/target/pipewise-server-0.1.0.jar /opt/pipewise-v2/pipewise-server.jar
sudo rm -rf /opt/pipewise-v2/web/*
sudo cp -r web/dist/* /opt/pipewise-v2/web/
sudo cp deploy/Caddyfile /opt/pipewise-v2/Caddyfile
sudo cp deploy/pipewise.service deploy/pipewise-web.service /etc/systemd/system/

if [ ! -f /opt/pipewise-v2/pipewise.env ]; then
  sudo tee /opt/pipewise-v2/pipewise.env >/dev/null <<ENV
PW_DB_URL=jdbc:postgresql://127.0.0.1:5432/pipewise
PW_DB_USER=pipewise
PW_DB_PASSWORD=pipewise
PW_AI_PROVIDER=mock
PW_WORKER_ENABLED=true
PW_WEBHOOK_ALLOW_PRIVATE=false
ENV
  sudo chmod 600 /opt/pipewise-v2/pipewise.env
fi

sudo systemctl daemon-reload
sudo systemctl enable --now pipewise pipewise-web
sudo systemctl restart pipewise pipewise-web
sleep 3
systemctl --no-pager --lines=0 status pipewise | head -3
systemctl --no-pager --lines=0 status pipewise-web | head -3

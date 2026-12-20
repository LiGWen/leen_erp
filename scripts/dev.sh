#!/usr/bin/env bash
# ============================================================
# Leen ERP 前后端分离开发脚本
#   后端：mvn spring-boot:run        -> http://localhost:8080（API + Swagger）
#   前端：vite dev server（代理 /api） -> http://localhost:5173（热更新）
#
# 用法：bash scripts/dev.sh
# 退出：Ctrl+C 会同时结束后端与前端进程
# 环境要求：JDK 21、Maven 3.8+、Node 18+
# ============================================================
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

command -v mvn  >/dev/null 2>&1 || { echo "错误：未找到 mvn（需要 Maven 3.8+）"; exit 1; }
command -v npm  >/dev/null 2>&1 || { echo "错误：未找到 npm（需要 Node 18+）"; exit 1; }

if [ -n "${JAVA_HOME:-}" ]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi

API_PID=""
cleanup() {
  if [ -n "$API_PID" ] && kill -0 "$API_PID" 2>/dev/null; then
    echo ""
    echo "正在停止后端（PID $API_PID）..."
    kill "$API_PID" 2>/dev/null || true
  fi
}
trap cleanup EXIT INT TERM

echo "==> 启动后端（http://localhost:8080）..."
mvn -q -Dmaven.test.skip=true spring-boot:run &
API_PID=$!

# 等待后端端口就绪（最多 90 秒）
for _ in $(seq 1 90); do
  if ! kill -0 "$API_PID" 2>/dev/null; then
    echo "错误：后端进程已退出，请查看上方日志"; exit 1
  fi
  if curl -fsS http://localhost:8080/actuator/health >/dev/null 2>&1; then
    echo "==> 后端已就绪"
    break
  fi
  sleep 1
done

echo "==> 启动前端（http://localhost:5173）..."
cd frontend
if [ ! -d node_modules ]; then
  if [ -f package-lock.json ]; then npm ci --no-audit --no-fund; else npm install --no-audit --no-fund; fi
fi
npm run dev

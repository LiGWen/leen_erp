#!/usr/bin/env bash
# ============================================================
# Leen ERP 一键构建脚本
#   1) 构建前端（Vite）           -> frontend/dist
#   2) 复制前端产物到后端静态资源   -> src/main/resources/static
#   3) Maven 打包单 JAR           -> target/leen-erp.jar
#
# 用法：
#   bash scripts/build.sh                 # 默认构建（跳过测试）
#   bash scripts/build.sh -Ppostgres      # 使用 PostgreSQL 驱动打包（额外参数透传给 mvn）
#   bash scripts/build.sh -Ptest test     # 运行测试（需联网拉取 test 依赖）
#
# 环境要求：Node 18+、npm、JDK 21、Maven 3.8+
# 提示：Windows 请在 Git Bash 中运行；若 JAVA_HOME 未设置，可先 export JAVA_HOME=...
# ============================================================
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

step() { printf '\n\033[1;35m==> %s\033[0m\n' "$1"; }

command -v node >/dev/null 2>&1 || { echo "错误：未找到 node（需要 Node 18+）"; exit 1; }
command -v npm  >/dev/null 2>&1 || { echo "错误：未找到 npm"; exit 1; }
command -v mvn  >/dev/null 2>&1 || { echo "错误：未找到 mvn（需要 Maven 3.8+）"; exit 1; }

if [ -n "${JAVA_HOME:-}" ]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi
java -version 2>&1 | head -1 || true

# ---------- 1) 前端 ----------
step "[1/3] 构建前端（frontend -> dist）"
(
  cd frontend
  if [ ! -d node_modules ]; then
    if [ -f package-lock.json ]; then npm ci --no-audit --no-fund; else npm install --no-audit --no-fund; fi
  fi
  npm run build
)

# ---------- 2) 复制静态资源 ----------
step "[2/3] 复制前端产物到 src/main/resources/static"
rm -rf src/main/resources/static
mkdir -p src/main/resources/static
cp -r frontend/dist/. src/main/resources/static/
echo "已复制 $(find src/main/resources/static -type f | wc -l | tr -d ' ') 个文件"

# ---------- 3) 后端打包 ----------
step "[3/3] Maven 打包（target/leen-erp.jar）"
if [ "$#" -gt 0 ] && printf '%s\n' "$@" | grep -q -- 'test'; then
  mvn -B "$@"
else
  mvn -B -Dmaven.test.skip=true package "$@"
fi

JAR="target/leen-erp.jar"
[ -f "$JAR" ] || { echo "错误：未找到构建产物 $JAR"; exit 1; }

SIZE="$(du -h "$JAR" | cut -f1)"
echo ""
echo "构建完成：$JAR（$SIZE）"
echo "启动命令：java -jar $JAR"
echo "访问地址：http://localhost:8080   演示账号：admin / Leen@2026（租户 leen）"

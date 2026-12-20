# syntax=docker/dockerfile:1
# ============================================================
# Leen ERP 多阶段构建
#   阶段 1 web : Node 22 构建前端（frontend -> dist）
#   阶段 2 api : Maven 3.9 + JDK 21 打包单 JAR（内置前端静态资源）
#   阶段 3 run : JRE 21 运行，数据持久化到 /app/data
# 构建：docker build -t leen-erp:1.0.0 .
# 运行：docker run -d -p 8080:8080 -v leen-erp-data:/app/data leen-erp:1.0.0
# ============================================================

# ---------- Stage 1: 前端构建 ----------
FROM node:22-alpine AS web
WORKDIR /build/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# ---------- Stage 2: 后端打包 ----------
FROM maven:3.9-eclipse-temurin-21 AS api
WORKDIR /build
# 先拷贝 pom 预热依赖缓存，再拷贝源码，充分利用构建缓存
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline || true
COPY src ./src
# 用本次构建的前端产物替换仓库内的静态资源，确保前后端版本一致
RUN rm -rf ./src/main/resources/static && mkdir -p ./src/main/resources/static
COPY --from=web /build/frontend/dist ./src/main/resources/static
RUN mvn -B -q -Dmaven.test.skip=true package

# ---------- Stage 3: 运行时镜像 ----------
FROM eclipse-temurin:21-jre
LABEL org.opencontainers.image.title="Leen ERP" \
      org.opencontainers.image.description="AI-native modular ERP scaffold (sales, purchase, inventory, production, finance + AI copilot)" \
      org.opencontainers.image.version="1.0.0" \
      org.opencontainers.image.licenses="MIT" \
      org.opencontainers.image.url="https://github.com/LiGWen/leen_erp"

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai"

# curl 用于容器健康检查（/actuator/health），tzdata 用于正确显示本地时间
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl tzdata \
    && rm -rf /var/lib/apt/lists/* \
    && ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone

WORKDIR /app
COPY --from=api /build/target/leen-erp.jar /app/app.jar

# H2 数据文件（./data）落在此目录，建议挂载为卷
VOLUME ["/app/data"]
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
    CMD curl -fsS http://127.0.0.1:8080/actuator/health || exit 1

# 数据库、JWT、AI 等全部通过环境变量注入（见 .env.example / docs/INSTALL.md）
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]

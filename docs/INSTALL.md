# 安装说明 · Leen ERP

本文档覆盖：环境要求、三种启动方式、数据库切换（H2 / MySQL / PostgreSQL）、完整配置项与环境变量、生产部署建议、常见问题。

---

## 1. 环境要求

| 场景 | 需要 | 说明 |
| --- | --- | --- |
| 直接运行发行 JAR | JDK 21+ | 无需 Node、无需安装数据库（内嵌 H2 文件库） |
| 源码构建 | JDK 21+、Maven 3.8+、Node.js 18+（推荐 20/22）、npm 9+ | 前端使用 Vite 6 构建 |
| 生产数据库 | MySQL 8.0+ 或 PostgreSQL 16+（可选） | 通过环境变量切换，无需改代码 |
| 容器部署 | Docker 24+、Docker Compose v2 | 仓库内置 Dockerfile 与 docker-compose.yml |

检查环境：

```bash
java -version     # 需为 21 或更高
mvn -version
node -v && npm -v
```

> 若机器上存在多个 JDK，请确保 `JAVA_HOME` 指向 JDK 21。Windows 示例：`set JAVA_HOME=D:\Java\jdk-21`；Linux/macOS：`export JAVA_HOME=/usr/lib/jvm/jdk-21`。

## 2. 方式一：一条命令运行（H2，推荐首次体验）

1. 获取 JAR：
   - 克隆仓库后本地构建（见第 3 节），产物在 `target/leen-erp.jar`；
   - 或从 GitHub Releases 下载 `leen-erp-1.0.0.jar`。
2. 启动：

```bash
java -jar target/leen-erp.jar
# 可选：指定端口与数据目录
SERVER_PORT=9090 java -jar target/leen-erp.jar
```

3. 首次启动会自动完成：
   - 在 `./data/` 下创建 H2 文件数据库 `leen_erp.mv.db`；
   - 创建全部表结构（`ddl-auto=update`）；
   - 初始化演示数据：7 个账号、2 个仓库、13 家往来单位、16 个商品、3 个 BOM、期初库存与期初凭证、19 张销售订单、7 张采购订单、6 张生产工单及收付款记录（约 10–15 秒）。
4. 浏览器访问 <http://localhost:8080>，使用 `admin / Leen@2026` 登录（租户 `leen`）。
5. 接口文档（Swagger UI）：<http://localhost:8080/swagger-ui.html>；健康检查：<http://localhost:8080/actuator/health>。

**重置演示数据**：停止服务后删除 `data/` 目录，重新启动即可重新初始化。

> 关闭演示数据初始化（生产环境建议）：`LEEN_DEMO_ENABLED=false`。此时仅创建表结构，不生成任何账号与业务数据，请通过数据库脚本或后续管理接口初始化管理员账号。

## 3. 方式二：源码构建

### 3.1 一键脚本

```bash
# Git Bash / Linux / macOS
export JAVA_HOME=/path/to/jdk-21
bash scripts/build.sh          # 构建前端 → 复制到 static → Maven 打包
java -jar target/leen-erp.jar
```

Windows PowerShell / CMD 可分别执行：

```bat
cd frontend && npm install && npm run build && cd ..
xcopy frontend\dist\* src\main\resources\static\ /E /Y
mvn -Dmaven.test.skip=true package
```

### 3.2 手动分步

```bash
# 后端编译与打包（首次会下载 Maven 依赖）
mvn -Dmaven.test.skip=true clean package

# 前端
cd frontend
npm install            # 首次约 1–2 分钟
npm run build          # 产出 dist/
npm run typecheck      # 可选：vue-tsc 类型检查
cd ..

# 把前端产物并入后端静态资源（单 JAR 托管）
rm -rf src/main/resources/static && mkdir -p src/main/resources/static
cp -r frontend/dist/. src/main/resources/static/
mvn -Dmaven.test.skip=true package
```

> 说明：`src/main/resources/static/` 中已提交一份前端构建产物，因此直接 `mvn package` 也能得到可运行的单 JAR；修改前端后请重新复制覆盖。

### 3.3 前后端分离开发

```bash
# 一条命令同时启动后端（8080）与前端热更新（5173），Ctrl+C 一并退出
bash scripts/dev.sh

# 或手动分两个终端：
# 终端 A：后端（8080）
mvn spring-boot:run
# 或 java -jar target/leen-erp.jar

# 终端 B：前端热更新（5173）
cd frontend && npm run dev
```

访问 <http://localhost:5173>。Vite 已配置 `/api` 代理到 `http://localhost:8080`，无需处理跨域。若前端部署在其他域名，请把来源加入 `leen.app.cors-allowed-origins`（见第 5 节）。

### 3.4 运行测试

测试依赖放在 `test` profile 中，需要联网下载测试库：

```bash
mvn -Ptest test
```

## 4. 数据库切换

默认使用 H2 文件库（MySQL 兼容模式），无需任何安装。切换数据库只需设置四个环境变量，并放入对应驱动（MySQL 驱动已内置；PostgreSQL 驱动在 `postgres` profile 中）：

### 4.1 MySQL 8

```bash
# 1. 建库（utf8mb4）
#    CREATE DATABASE leen_erp DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

# 2. 启动
export DB_URL='jdbc:mysql://127.0.0.1:3306/leen_erp?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true'
export DB_USERNAME=root
export DB_PASSWORD=your_password
export DB_DRIVER=com.mysql.cj.jdbc.Driver
java -jar target/leen-erp.jar
```

### 4.2 PostgreSQL 16

```bash
# 打包时启用 postgres profile 以引入驱动
mvn -Ppostgres -Dmaven.test.skip=true package

export DB_URL='jdbc:postgresql://127.0.0.1:5432/leen_erp'
export DB_USERNAME=postgres
export DB_PASSWORD=your_password
export DB_DRIVER=org.postgresql.Driver
java -jar target/leen-erp.jar
```

> 表结构由 JPA `ddl-auto=update` 自动维护，适合脚手架与中小项目；大型生产环境建议改为 `validate` 并配合 Flyway/Liquibase 管理版本化 DDL。

### 4.3 Docker Compose（JAR + 数据卷）

```bash
docker compose up -d --build
docker compose logs -f leen-erp
# 停止：docker compose down（数据保留在命名卷 leen-erp-data 中）
```

`docker-compose.yml` 中同时给出了 MySQL 8 的示例注释，取消注释并把 `DB_*` 指向 `mysql` 服务即可切换。

## 5. 配置项与环境变量

`src/main/resources/application.yml` 中所有关键配置都支持环境变量覆盖（仓库根目录的 `.env.example` 可作为模板，复制为 `.env` 使用，`.env` 已被 `.gitignore` 忽略）：

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | HTTP 端口（同时托管前端页面、API、Swagger） |
| `DB_URL` | `jdbc:h2:file:./data/leen_erp;MODE=MySQL;DATABASE_TO_LOWER=TRUE;AUTO_SERVER=TRUE` | JDBC 连接串；H2 数据文件位于 `./data/` |
| `DB_USERNAME` | `sa` | 数据库用户名 |
| `DB_PASSWORD` | 空 | 数据库密码 |
| `DB_DRIVER` | `org.h2.Driver` | 驱动类名（MySQL：`com.mysql.cj.jdbc.Driver`，PG：`org.postgresql.Driver`） |
| `JPA_DDL_AUTO` | `update` | Hibernate 表结构策略（`update` / `validate` / `none`） |
| `LEEN_JWT_SECRET` | 演示默认值 | JWT 签名密钥，**生产必须修改**（建议 32 位以上随机串） |
| `LEEN_JWT_EXPIRE_HOURS` | `24` | 登录令牌有效小时数 |
| `LEEN_DEMO_ENABLED` | `true` | 是否在首次启动时初始化演示账号与演示数据；生产设为 `false` |
| `LEEN_AI_API_KEY` | 空 | 云端大模型密钥；为空时使用本地确定性引擎 |
| `LEEN_AI_BASE_URL` | `https://api.deepseek.com` | OpenAI 兼容接口地址 |
| `LEEN_AI_MODEL` | `deepseek-chat` | 模型名称 |
| `leen.ai.temperature` | `0.4` | 生成温度（`application.yml` 或 `--leen.ai.temperature=0.3`） |
| `leen.ai.max-tokens` | `1200` | 单次回答最大 token |
| `leen.ai.timeout-seconds` | `45` | 大模型请求超时 |
| `LEEN_AI_LEAD_TIME_DAYS` | `7` | 智能补货：采购提前期（天），等价配置项 `leen.ai.lead-time-days` |
| `LEEN_AI_COVER_DAYS` | `14` | 智能补货：目标覆盖天数，等价配置项 `leen.ai.cover-days` |
| `leen.app.cors-allowed-origins` | `localhost:5173/4173/8088` | 前后端分离部署时允许的跨域来源 |
| `spring.threads.virtual.enabled` | `true` | 启用虚拟线程（Java 21） |

常用启动覆盖示例：

```bash
java -jar target/leen-erp.jar \
  --server.port=9090 \
  --leen.ai.lead-time-days=10 \
  --leen.ai.cover-days=21
```

## 6. 生产部署建议

1. **必须修改** `LEEN_JWT_SECRET`，关闭演示数据（`LEEN_DEMO_ENABLED=false`），改用 MySQL / PostgreSQL。
2. **反向代理**：Nginx 将 80/443 转发到 `127.0.0.1:8080`，并开启 HTTPS。注意 SSE 接口 `POST /api/ai/chat` 需要关闭代理缓冲：

   ```nginx
   location / {
       proxy_pass http://127.0.0.1:8080;
       proxy_set_header Host $host;
       proxy_set_header X-Real-IP $remote_addr;
       proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
       proxy_buffering off;          # 保障 AI 流式输出
       proxy_read_timeout 120s;
   }
   ```

3. **数据备份**：H2 备份 `data/leen_erp.mv.db`；MySQL/PG 使用常规逻辑或物理备份。
4. **进程守护**：使用 systemd、Docker restart policy 或容器编排平台；JVM 内存建议 `-Xms512m -Xmx2g` 起步。
5. **账号安全**：首次登录后在「用户与角色」中重置默认密码，按岗位创建独立账号，避免共用管理员账号。
6. **大模型数据合规**：开启云端大模型时，发送给模型的内容包含经营快照与用户问题；请按企业合规要求选择境内模型服务或保持本地引擎模式。

## 7. 常见问题（FAQ）

**Q1：启动报 `Port 8080 was already in use`？**
使用 `SERVER_PORT=9090 java -jar target/leen-erp.jar` 或 `--server.port=9090` 更换端口。

**Q2：启动日志提示 JDK 版本错误 / `UnsupportedClassVersionError`？**
当前 `JAVA_HOME` 不是 JDK 21。执行 `java -version` 确认，切换 `JAVA_HOME` 后重试。

**Q3：页面打开是 404 或空白？**
确认访问的是 `http://localhost:8080`（由后端托管前端）。若自行构建前端，请确认已把 `frontend/dist` 复制到 `src/main/resources/static/` 并重新打包；开发模式请访问 `http://localhost:5173`。

**Q4：刷新前端路由（如 `/sales/orders`）出现 Whitelabel 404？**
本版本已内置 SPA 回退（`WebMvcConfig` 将非 API、非静态资源路径回退到 `index.html`）。若在旧版本或自行改造的部署中出现，请检查反向代理是否把路径转发到了后端 8080 端口。

**Q5：登录提示“登录已失效，请重新登录”？**
Token 过期（默认 24 小时）或 `LEEN_JWT_SECRET` 变更后旧令牌失效，重新登录即可。

**Q6：AI 助手显示“本地智能引擎”，如何切换到云端大模型？**
设置 `LEEN_AI_API_KEY`（以及可选的 `LEEN_AI_BASE_URL`、`LEEN_AI_MODEL`）后重启。顶栏芯片会变为“AI 云端引擎已连接”。若密钥无效，会自动降级本地引擎，不会影响使用。

**Q7：Maven 首次打包卡在下载依赖？**
首次构建需要联网下载 Spring Boot 等依赖，请检查网络或配置国内镜像（在 `~/.m2/settings.xml` 中配置阿里云 Maven 镜像）。测试相关依赖已隔离到 `test` profile，日常打包使用 `-Dmaven.test.skip=true` 不会拉取。

**Q8：演示数据想换成自己的数据？**
生产环境设置 `LEEN_DEMO_ENABLED=false` 并使用空库；或删除 `data/` 后重启。也可以通过「基础资料」页面维护自己的客户、供应商、商品与仓库，并删除或忽略演示单据。

**Q9：如何查看数据库里的表？**
H2 控制台未在默认配置中开启；可直接使用 IntelliJ IDEA / DBeaver 连接 `./data/leen_erp`（`AUTO_SERVER=TRUE` 支持多进程连接），或通过 API 与页面查看全部业务数据。

---

需要部署协助、定制开发或培训交付，请联系：**leen_wh@163.com**。

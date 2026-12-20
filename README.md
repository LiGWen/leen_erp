<div align="center">

# Leen ERP

**精巧、现代、AI 原生的企业资源计划脚手架**

覆盖 销售 · 采购 · 库存 · 生产 · 财务 全链路业务闭环，内置 AI 助手、经营洞察、智能预测、智能补货与 AI 文书

[![Java](https://img.shields.io/badge/Java-21-orange.svg)](#)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.6-6DB33F.svg)](#)
[![Vue](https://img.shields.io/badge/Vue-3.5-42b883.svg)](#)
[![TypeScript](https://img.shields.io/badge/TypeScript-5.6-3178C6.svg)](#)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Version](https://img.shields.io/badge/Version-v1.0.1-4f46e5.svg)](CHANGELOG.md)

[产品介绍](docs/PRODUCT.md) · [安装部署](docs/INSTALL.md) · [使用说明](docs/USAGE.md) · [扩展开发](docs/EXTEND.md) · [项目说明](docs/PROJECT.md) · [版本历程](CHANGELOG.md) · [宣传视频](docs/video/leen-erp-promo.mp4)

</div>

![Leen ERP 经营驾驶舱](docs/screenshots/dashboard.jpg)

## 宣传视频（98 秒 · 中文配音）

[![Leen ERP 宣传视频](docs/video/poster.jpg)](docs/video/leen-erp-promo.mp4)

> 1080p 中文配音版：[`docs/video/leen-erp-promo.mp4`](docs/video/leen-erp-promo.mp4)（16 个场景、97.6 秒，云希神经网络语音旁白 + 响度标准化，覆盖品牌、驾驶舱、AI 三件套、五大业务域与移动端）；分镜脚本、旁白台本与重制方法见 [`docs/video/storyboard.md`](docs/video/storyboard.md)。

## 为什么是 Leen ERP

市面上的开源 ERP 要么过于庞大难以上手（Odoo、OFBiz），要么偏重单一模块、业财割裂（多数国内脚手架）。Leen ERP 选择了一条更精巧的路线：

- **全业务闭环**：客户 → 销售订单 → 库存预占 → 发货 → 应收 → 回款；供应商 → 采购订单 → 到货入库 → 应付 → 付款；BOM → 工单 → 齐套领料 → 分批完工 → 材料成本归集。单据状态机驱动，环环相扣。
- **业财一体**：每张单据自动生成**借贷必平**的复式记账凭证，科目余额、账龄分析、现金流实时汇总，账实始终一致。
- **AI 真正嵌入流程**：不是外挂一个聊天框——经营洞察直接跳到对应业务页面，补货建议可一键转采购，AI 文书用真实单据数据做底稿，所有 AI 能力都读取当前租户的真实业务数据。
- **零配置即可跑**：一条 `java -jar` 命令启动，内嵌 H2 数据库 + 自动初始化 6 个月演示数据（7 个账号、19 张销售单、7 张采购单、6 张工单与全部凭证），5 分钟完成完整演示。
- **为扩展而生**：模块化单体 + 清晰的分层约定 + 统一基类/响应体/权限码/审计，新增一个业务模块只需按模板补齐 5 个文件。
- **大模型可选**：默认使用本地确定性 AI 引擎（离线可用、数字零误差）；配置任意 OpenAI 兼容大模型密钥（DeepSeek、通义千问、OpenAI 等）即可升级为开放式对话与文书润色。

## 产品截图

| AI 助手（SSE 流式对话） | AI 文书（基于真实账款的催款函） |
| :---: | :---: |
| ![AI 助手](docs/screenshots/ai-assistant.jpg) | ![AI 文书](docs/screenshots/ai-drafts.jpg) |

| 智能预测与补货 | 销售订单闭环 |
| :---: | :---: |
| ![智能预测](docs/screenshots/ai-forecast.jpg) | ![销售订单](docs/screenshots/sales-orders.jpg) |

| 库存余额与预警 | 总账凭证 |
| :---: | :---: |
| ![库存余额](docs/screenshots/inventory.jpg) | ![总账凭证](docs/screenshots/ledger.jpg) |

## 功能全景

| 业务域 | 核心能力 |
| --- | --- |
| 经营驾驶舱 | 本月营收/毛利及环比、库存资产、应收应付、销售趋势、客户/商品 TOP5、订单漏斗、账龄、现金流、AI 洞察、快捷入口 |
| AI 智能中枢 | **AI 助手**（SSE 流式、多轮会话持久化、意图路由、建议追问）、**智能预测**（线性回归 + 80% 置信区间 + R²）、**智能补货**（出库速度 + 安全库存 + 提前期/覆盖天数）、**AI 文书**（催款函 / 客户跟进 / 采购催货 / 订单摘要 × 3 种语气） |
| 销售管理 | 销售订单草稿 → 确认（授信校验 + 库存预占）→ 发货（扣减库存、结转成本、确认收入与销项税、生成应收与凭证）→ 取消（释放预占） |
| 采购管理 | 采购订单草稿 → 确认 → 到货入库（按不含税价计入存货 + 进项税 → 应付 → 凭证）→ 取消 |
| 库存管理 | 库存余额（现存/预占/可用/移动加权平均成本）、库存流水（9 类业务）、盘点调整（盘盈盘亏自动过账）、调拨、低库存/缺货/超储预警 |
| 生产制造 | BOM 物料清单（单位成本与毛利率估算、版本与启停）、生产工单（下达预占、开工、按比例领料、分批完工入库、材料成本归集） |
| 财务管理 | 应收/应付、逾期跟踪、登记收款/付款（自动核销 + 凭证）、收付款记录、总账凭证、科目余额表、账龄、现金流 |
| 基础资料 | 客户、供应商（授信额度、账期、评级）、商品（实物/服务、税率、安全库存/上限）、仓库 |
| 系统与扩展 | 用户与 7 类角色权限矩阵、操作审计、OpenAPI 文档、多租户隔离 |

## 技术栈

| 层次 | 选型 |
| --- | --- |
| 后端 | Java 21 · Spring Boot 3.3.6 · Spring Security + JWT（jjwt 0.12）· Spring Data JPA / Hibernate 6 · 虚拟线程 · springdoc-openapi |
| 数据库 | 默认 H2（文件模式，MySQL 兼容）；可切换 MySQL 8 / PostgreSQL 16（仅需环境变量） |
| 前端 | Vue 3.5 · TypeScript 5.6 · Vite 6 · Element Plus 2.9 · Pinia · Vue Router 4 · ECharts 5 · marked + DOMPurify · Axios |
| AI | 本地确定性引擎（内置）；OpenAI 兼容协议（DeepSeek / 通义 / OpenAI 等），SSE 流式输出 |
| 交付 | 单 JAR 同时托管前端静态资源；Dockerfile / docker-compose；GitHub Actions CI |

## 快速开始

### 方式一：一条命令运行（推荐体验）

```bash
# 需要 JDK 21+
java -jar target/leen-erp.jar
# 首次启动会自动建库并初始化演示数据；打开 http://localhost:8080
```

使用演示账号登录：

| 角色 | 账号 | 密码 | 说明 |
| --- | --- | --- | --- |
| 系统管理员 | `admin` | `Leen@2026` | 全部权限，推荐首次体验 |
| 销售专员 | `sales` | `Leen@2026` | 销售订单（可操作）、客户、库存查看、AI |
| 采购专员 | `buyer` | `Leen@2026` | 采购订单（可操作）、供应商、库存查看、AI |
| 财务主管 | `finance` | `Leen@2026` | 应收、应付、收付款、总账（可操作）+ 销售/采购只读 + AI |
| 仓储主管 | `warehouse` | `Leen@2026` | 库存、盘点、调拨、仓库、AI |
| 生产计划员 | `planner` | `Leen@2026` | BOM、工单（可操作）、库存查看、AI |
| 管理层只读 | `viewer` | `Leen@2026` | 全部业务页面只读 + AI 智能中枢 |

> 租户编码默认 `leen`；不同角色登录后菜单、路由与接口权限自动收敛，便于演示 RBAC 权限矩阵。

### 方式二：源码构建（前后端）

```bash
# 1. 后端（JDK 21 + Maven 3.8+）
mvn -Dmaven.test.skip=true package

# 2. 前端（Node 18+）
cd frontend
npm install
npm run build                      # 产出 frontend/dist
cd ..
# 将前端产物复制进后端静态资源，实现单 JAR 托管
cp -r frontend/dist/. src/main/resources/static/     # Windows: xcopy frontend\dist\* src\main\resources\static\ /E /Y
mvn -Dmaven.test.skip=true package
```

也可以前后端分离开发：后端 `java -jar target/leen-erp.jar`（或 `mvn spring-boot:run`），前端 `cd frontend && npm run dev`（Vite 已代理 `/api` 到 `localhost:8080`）。仓库内置 `scripts/build.sh` 一键完成上述全部步骤。

### 方式三：Docker

```bash
docker compose up -d --build
# 打开 http://localhost:8080，数据持久化在 leen-erp-data 卷
```

更多部署方式（MySQL / PostgreSQL、环境变量清单、反向代理、常见问题）见 [安装说明](docs/INSTALL.md)。

### 启用云端大模型（可选）

不配置任何密钥也能完整使用 AI 功能（本地确定性引擎）。若要开启开放式对话与文书润色：

```bash
export LEEN_AI_API_KEY=sk-xxxxxx                 # 任意 OpenAI 兼容密钥（DeepSeek 等）
export LEEN_AI_BASE_URL=https://api.deepseek.com
export LEEN_AI_MODEL=deepseek-chat
java -jar target/leen-erp.jar
```

## 项目结构

```text
leen_erp/
├── src/main/java/com/leen/erp/        # 后端：按业务域划分模块化单体
│   ├── common/                         # 统一响应、异常、租户上下文、基类、金额工具
│   ├── config/                         # 安全、JWT、AI、线程池、SPA 托管
│   ├── security/                       # 登录认证、用户、角色、权限
│   ├── platform/                       # 单据编号、审计日志、系统管理
│   ├── masterdata/                     # 客户、供应商、商品、仓库
│   ├── sales/  purchase/               # 销售、采购订单闭环
│   ├── inventory/                      # 库存余额、流水、盘点、调拨
│   ├── production/                     # BOM、工单
│   ├── finance/                        # 复式记账、应收应付、收付款
│   ├── dashboard/                      # 经营驾驶舱聚合
│   ├── ai/                             # AI 网关、洞察、预测、补货、文书、对话
│   └── demo/                           # 演示数据初始化
├── src/main/resources/                 # application.yml、前端构建产物 static/
├── frontend/                           # Vue 3 + TS 前端工程（30+ 页面）
├── docs/                               # 产品、安装、使用、扩展、项目说明、版本说明、视频、截图
├── scripts/                            # 构建 / 启动 / 配音与视频生成脚本
├── Dockerfile / docker-compose.yml
└── CHANGELOG.md
```

## 文档导航

| 文档 | 内容 |
| --- | --- |
| [docs/PRODUCT.md](docs/PRODUCT.md) | 产品介绍：定位、目标客户、核心价值、能力地图、商业模式 |
| [docs/INSTALL.md](docs/INSTALL.md) | 安装说明：环境要求、三种启动方式、数据库切换、配置项、常见问题 |
| [docs/USAGE.md](docs/USAGE.md) | 使用说明：角色与权限、六大业务剧本、AI 功能用法、常见操作 |
| [docs/EXTEND.md](docs/EXTEND.md) | 扩展说明：架构约定、新增业务模块、新增 AI 能力、前端规范、发布流程 |
| [docs/PROJECT.md](docs/PROJECT.md) | 项目说明：调研结论、架构设计、数据模型、业务闭环、会计映射、路线图 |
| [CHANGELOG.md](CHANGELOG.md) | 版本总览与每个版本的详细变更（另见 `docs/versions/`） |
| [docs/video/](docs/video/) | 产品宣传视频（中文配音）、分镜脚本与旁白台本 |
| [docs/marketing/douyin.md](docs/marketing/douyin.md) | 抖音宣传文案：15/45/30 秒口播脚本、标题库、话题标签、评论区话术与发布建议 |

## 联系我们

- **商务合作 · 私有化部署 · 二次开发 · 培训交付**：**leen_wh@163.com**
- GitHub：<https://github.com/LiGWen/leen_erp>
- 欢迎提交 Issue 与 Pull Request；商业授权与定制合作请邮件说明需求场景与团队规模。

## License

MIT License · © 2026 Leen ERP

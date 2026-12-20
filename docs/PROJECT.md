# 项目说明 · Leen ERP

本文档说明项目的来龙去脉：为什么做、调研了什么、如何设计、数据模型与业务闭环是什么、AI 如何融入、当前边界与后续路线图。适合架构评审、技术选型参考与二次开发前阅读。

---

## 1. 项目背景

ERP（企业资源计划）是企业数字化的主干系统，但落地时的典型矛盾是：

- 国际开源 ERP（Odoo、ERPNext、Apache OFBiz、Adempiere）功能全面，但体系庞大、概念繁多，二次开发与定制的学习成本高；
- 国内大量“ERP 脚手架”偏重权限与代码生成，缺少真正的业务闭环与财务核算，业务和财务是两张皮；
- 大模型浪潮下，多数产品把 AI 做成独立的聊天窗口，回答与真实业务数据脱节，难以形成“洞察 → 行动”的闭环。

**Leen ERP 的目标**：做一套**精巧、现代、开箱即用且可扩展**的全业务 ERP 脚手架——把 ERP 的共性骨架（主数据、单据状态机、库存流水、复式记账、权限与审计）做扎实，把 AI 能力嵌入具体业务动作，并把一切约定与扩展方式写清楚，让企业和开发者都能在此基础上快速交付。

## 2. 调研结论（主流 ERP 框架与底层逻辑）

在动手之前，我们系统梳理了市面上几类代表性 ERP 的架构与设计哲学：

| 项目 | 技术栈 | 模块化方式 | 核心设计亮点 | 借鉴与取舍 |
| --- | --- | --- | --- | --- |
| **Odoo** | Python · PostgreSQL · OWL 前端 | 模块化 App，开放核心 | 以“业务对象 + 工作流 + ORM 元数据”驱动；模块可插拔 | 借鉴“按业务域组织 + 模块自治”；舍弃其庞大的 XML 视图与强耦合 ORM 体系 |
| **ERPNext** | Python · MariaDB · Frappe · Vue | DocType 元数据驱动，低代码建模 | 一切业务单据都是 DocType，由元数据生成表单/列表/权限 | 借鉴“单据驱动、状态机清晰”；考虑 Java 生态与类型安全，选择显式实体与显式 DTO |
| **Apache OFBiz** | Java · 多库 | 组件化，实体引擎 + 服务引擎 | 通用实体与服务工作流，适合大型定制 | 借鉴“服务是业务唯一入口”；舍弃其重量级配置与陈旧前端 |
| **Adempiere / iDempiere** | Java · PostgreSQL · OSGi | 模型驱动，字典表驱动 | 会计引擎与单据模型严谨 | 借鉴“业务事件 → 会计凭证”的映射；简化科目体系以降低认知负担 |
| **RuoYi / JeecgBoot 等国内脚手架** | Java · Vue · MySQL | 代码生成 + RBAC | 权限、代码生成、快速 CRUD | 借鉴“统一的权限码 + 前后端一致鉴权”；补齐其缺失的业务闭环与业财一体 |
| **SAP / 金蝶 / 用友（商业 ERP）** | 多 | 按业务域拆分 | 主数据、单据流、财务核算一体化 | 借鉴“库存移动必须留痕、财务凭证必须平衡”的内控思想，简化为适合成长型企业的版本 |

### 2.1 ERP 的共性底层逻辑

1. **主数据**：客户、供应商、商品、仓库是所有单据的基石，决定价格、税率、库存上下限与授信/账期。
2. **单据与状态机**：订单、工单、收付款都是“草稿 → 审核/确认 → 执行 → 关闭/取消”，每一次流转触发可预期的业务后果。
3. **库存移动流水**：任何数量变化都必须生成带符号的流水，记录变动前后结存与单位成本；库存余额是流水的汇总，而非独立维护的数字。
4. **业务闭环**：销售（下单→审核→库存校验/预占→发货→应收→回款）；采购（下单→确认→到货入库→应付→付款）；生产（BOM→工单→领料→完工→成本）。
5. **财务过账**：每个业务事件都对应一组借贷平衡的会计凭证；应收应付是业务与账务的桥梁。
6. **权限与审计**：谁在什么时间对哪张单据做了什么，必须可追溯；权限控制要同时覆盖菜单、页面与接口。

### 2.2 技术架构趋势

- **模块化单体优先**：大多数企业的业务复杂度与团队规模不足以支撑过早微服务化；模块化单体（清晰模块边界 + 跨模块只调服务）可以低成本获得可维护性与未来拆分能力。
- **多租户与统一基座**：租户、审计字段、单据编号、统一响应与异常处理应由基座提供，而非每个模块重复实现。
- **开放 API 与可集成**：OpenAPI 文档、REST 接口、事件扩展点是 ERP 与外部系统（电商、MES、CRM、BI）集成的基础。
- **主数据 + 移动加权平均成本**：对成长型企业而言，移动加权平均在准确性与实现复杂度之间取得了良好平衡。

### 2.3 AI 在 ERP 中的落地趋势

调研发现，AI 真正产生价值的场景不是“聊天”，而是**嵌入业务动作**：

| 趋势 | Leen ERP 的落地 |
| --- | --- |
| 自然语言问数（ChatBI / Copilot） | AI 助手：意图路由到真实数据，回答带明细与追问建议，SSE 流式呈现 |
| 主动式经营洞察与异常检测 | AI 经营洞察：逾期应收、低库存/缺货、滞销、超储、授信集中、毛利承压、齐套缺口、销售动能等，带严重级别与业务跳转 |
| 需求预测与智能补货 | 线性回归销售预测（置信区间 + R²）+ 基于出库速度、安全库存与提前期的补货清单 |
| AI 文书生成 | 催款函、客户跟进、采购催货、订单摘要：事实取自单据，大模型只做表达润色 |
| 流程自动化 | 单据流转自动触发库存、应收应付与凭证；AI 洞察与补货建议直达业务页面 |

**关键判断**：AI 的“可信度”来自约束——数字必须可追溯到业务数据，建议必须能落到具体单据或页面。因此 Leen ERP 采用“本地确定性引擎 + 可选云端大模型”的双层架构。

---

## 3. 架构设计

### 3.1 总体架构

```text
┌──────────────────────────── 浏览器（单页应用） ────────────────────────────┐
│ Vue 3.5 + TypeScript + Vite 6 + Element Plus + Pinia + ECharts + Axios   │
│ · AppLayout（侧边栏 / 顶栏 / 抽屉式移动导航）                              │
│ · 21 个业务页面 + 6 个通用组件 + 设计系统 CSS                              │
│ · aiApi.chatStream：fetch + ReadableStream 解析 SSE（meta/delta/done/error）│
└──────────────┬───────────────────────────────────┬─────────────────────────┘
               │ /api/**（Bearer JWT、X-Tenant-Id） │ POST /api/ai/chat（SSE）
┌──────────────▼───────────────────────────────────▼─────────────────────────┐
│ Spring Boot 3.3.6（Java 21、虚拟线程、模块化单体）                          │
│ 安全层：JwtAuthenticationFilter → SecurityUtils / TenantContext → @PreAuthorize │
│ 业务域：sales · purchase · inventory · production · finance · masterdata    │
│ 平台层：platform.sequence（单号）· platform.audit（审计）· platform.system   │
│ 聚合层：dashboard（驾驶舱聚合查询）                                          │
│ AI 层：AiController(SSE) · AiAssistantService · AiInsightService            │
│        · ForecastService · AiDraftService · AiGateway(OpenAI 兼容)        │
│ 交付层：WebMvcConfig（SPA 回退）· springdoc-openapi · Actuator              │
└──────────────┬──────────────────────────────────────────────────────────────┘
               │ Spring Data JPA / Hibernate 6（@TenantId、审计字段、事务）
       ┌───────▼────────┐   ┌──────────────┐   ┌──────────────────┐
       │ H2 文件库(默认) │   │ MySQL 8      │   │ PostgreSQL 16    │
       └────────────────┘   └──────────────┘   └──────────────────┘
               │
       OpenAI 兼容大模型（可选；无密钥自动降级本地确定性引擎）
```

### 3.2 后端关键设计

| 关注点 | 设计 | 位置 |
| --- | --- | --- |
| 统一基类 | `id`、`tenantId`、`createdAt/updatedAt`、`createdBy/updatedBy` 自动填充 | `common/BaseEntity.java` |
| 多租户 | Hibernate 6 `@TenantId` + `CurrentTenantIdentifierResolver` + `TenantContext`；查询自动加租户条件 | `common/TenantContext.java`、`config/HibernateConfig.java` |
| 认证与鉴权 | 无状态 JWT（HS256，jjwt 0.12）；过滤器解析令牌并写入租户与权限到 `SecurityContext`；方法级 `@PreAuthorize` | `security/`、`config/SecurityConfig.java` |
| 统一异常 | `BizException`（400/403/404/409）+ `GlobalExceptionHandler` → `ApiResponse.error` | `common/` |
| 单据编号 | 悲观锁序列表，`前缀 + yyyyMMdd + 4 位流水` | `platform/sequence/` |
| 审计 | 关键动作同步落库（模块、动作、对象、摘要、详情） | `platform/audit/` |
| 库存口径 | `StockBalance`（现存/预占/可用/移动加权平均成本）+ `StockMovement`（不可变流水） | `inventory/` |
| 复式记账 | `JournalEntry`/`JournalLine`，过账时强制借贷平衡；简化科目枚举 `Account` | `finance/LedgerService.java` |
| 聚合查询 | 驾驶舱在内存中按当前租户聚合订单/库存/财务视图，避免重型 SQL | `dashboard/DashboardService.java` |
| 异步与流式 | `@EnableAsync` + 虚拟线程执行器 `aiExecutor` 推送 SSE 事件 | `config/AiConfig.java`、`ai/AiController.java` |
| 单 JAR 托管前端 | `WebMvcConfig` 将非 API、无扩展名路径回退到 `index.html` | `config/WebMvcConfig.java` |

### 3.3 前端关键设计

- **路由与菜单同源**：`router/nav.ts` 是菜单的唯一数据源，`router/index.ts` 的 `meta.permission` 与之一致；全局守卫在未登录时跳转登录页，无权时回到首个可访问页面。
- **统一请求层**：`api/http.ts` 注入令牌与租户头，响应拦截器兼容 `{code,message,data}` 与裸对象两种成功响应，统一错误提示与 401 处理。
- **设计系统**：`styles/index.css` 以 CSS 变量定义色板/圆角/阴影，提供卡片、统计卡、状态胶囊、筛选胶囊、排行条、信纸文书、AI 对话等页面级样式；断点 1280 / 1024 / 900 / 760，900px 以下侧边栏转为抽屉。
- **SSE 客户端**：`aiApi.chatStream` 用 `fetch` 读取 `ReadableStream`，按 `\n\n` 切分事件块，回调 `onMeta/onDelta/onDone/onError`，支持 `AbortController` 中止。

### 3.4 代码规模与模块清单

| 类别 | 内容 |
| --- | --- |
| 后端 | 13 个包、94 个 Java 源文件：实体/仓库/服务/控制器按业务域组织 |
| 前端 | 22 个视图与布局、7 个通用组件（含分页条）、`usePager` 分页组合式函数，以及 API/类型/路由/Store/样式/工具等模块 |
| 文档 | 产品、安装、使用、扩展、项目说明；版本说明 4 篇；分镜脚本与宣传视频；全套截图 |
| 工程化 | `.gitignore`、`scripts/build.sh`、`Dockerfile`、`docker-compose.yml`、GitHub Actions CI |

---

## 4. 数据模型概览

### 4.1 主数据

| 实体 | 表 | 关键字段 |
| --- | --- | --- |
| `Partner` | `md_partner` | type（CUSTOMER/SUPPLIER/BOTH）、code、name、contact、creditLimit、settlementDays、rating、status |
| `Product` | `md_product` | sku、name、category、spec、unit、productType（GOODS/SERVICE）、salePrice、purchasePrice、standardCost、taxRate、safetyStock、maxStock、status |
| `Warehouse` | `md_warehouse` | code、name、location、manager、phone、defaultFlag、status |

### 4.2 交易单据

| 实体 | 说明 | 状态机 |
| --- | --- | --- |
| `SalesOrder` / `SalesOrderLine`（`sal_sales_order` / `sal_sales_order_line`） | 客户、仓库、日期、含税/不含税/税额、成本、毛利、明细 | DRAFT → CONFIRMED → SHIPPED；DRAFT/CONFIRMED → CANCELLED |
| `PurchaseOrder` / `PurchaseOrderLine`（`pur_purchase_order` / `pur_purchase_order_line`） | 供应商、入库仓库、金额、明细 | DRAFT → CONFIRMED → RECEIVED；DRAFT/CONFIRMED → CANCELLED |
| `Bom` / `BomLine`（`mfg_bom` / `mfg_bom_line`） | 成品、版本、组件与单位用量、启停 | active 开关；被工单引用后不可修改 |
| `WorkOrder`（`mfg_work_order`） | BOM、计划/完工数量、仓库、材料成本 | DRAFT → RELEASED → IN_PROGRESS → COMPLETED；未完工前可 CANCELLED（支持分批完工） |

### 4.3 库存

| 实体 | 说明 |
| --- | --- |
| `StockBalance`（`inv_stock_balance`） | 商品 + 仓库唯一；quantity（现存）、lockedQuantity（预占）、availableQuantity（可用）、avgCost（移动加权平均成本）；`stockStatus` 动态计算 NORMAL/LOW/OUT/OVER |
| `StockMovement`（`inv_stock_movement`） | 不可变流水：movementNo、movementType（PURCHASE_IN/SALES_OUT/PRODUCTION_ISSUE/PRODUCTION_RECEIPT/ADJUST_IN/ADJUST_OUT/TRANSFER_IN/TRANSFER_OUT/OPENING）、带符号数量、beforeQty/afterQty、unitCost、amount、sourceType、sourceNo、occurredAt、operator |

**移动加权平均成本公式**：入库后新成本 =（原数量 × 原成本 + 入库数量 × 入库单价不含税）÷（原数量 + 入库数量）；出库按出库前成本结转。

### 4.4 财务

| 实体 | 说明 |
| --- | --- |
| `JournalEntry` / `JournalLine`（`fin_journal_entry` / `fin_journal_line`） | 凭证头（entryNo、entryDate、sourceType、sourceNo、description）+ 分录（accountCode、debit、credit、description）；过账时校验借贷合计相等 |
| `Account`（枚举） | BANK 1001 银行存款、AR 1122 应收账款、INVENTORY 1405 存货、AP 2202 应付账款、TAX 2221 应交税费、CAPITAL 4001 实收资本、REVENUE 6001 主营业务收入、COGS 6401 主营业务成本、ADJUST 6711 存货盘盈盘亏 |
| `Receivable`（`fin_receivable`） | 应收单：arNo、客户、来源、开票日、到期日、金额、已收、未收、状态 UNPAID/PARTIAL/PAID；显示状态叠加 OVERDUE 与逾期天数 |
| `Payable`（`fin_payable`） | 应付单：结构同上，往来对象为供应商 |
| `PaymentRecord`（`fin_payment_record`） | 收付款记录：paymentNo、direction（RECEIPT/PAYMENT）、往来单位、来源单据、金额、结算方式、日期、参考号、操作人 |

### 4.5 平台与 AI

| 实体 | 说明 |
| --- | --- |
| `UserAccount`（`sys_user`） | 用户名、姓名、角色、部门、邮箱、手机、启用状态、最近登录、密码哈希（BCrypt） |
| `DocSequence`（`sys_sequence`） | 单据编号序列（前缀 + 日期） |
| `AuditLog`（`sys_audit_log`） | 模块、动作、对象类型/ID、摘要、详情 |
| `AiConversation` / `AiMessage`（`sys_ai_conversation` / `sys_ai_message`） | AI 会话与消息（角色、内容、引擎、模式、时间），按当前用户隔离 |

---

## 5. 业务闭环与会计映射

```text
销售：草稿 ──确认──▶ 待发货 ──发货──▶ 已发货
        │  校验授信 + 预占库存      │  扣库存/结转成本/确认收入/生成应收+凭证
        └────────取消（释放预占）     └─▶ 应收单 ──收款──▶ 收付款记录 + 银行收款凭证

采购：草稿 ──确认──▶ 待到货 ──到货入库──▶ 已入库
                              │  存货+进项税/应付 + 采购入库凭证
                              └─▶ 应付单 ──付款──▶ 收付款记录 + 银行付款凭证

生产：BOM ──新建──▶ 工单草稿 ──下达──▶ 已下达（齐套预占）──开工──▶ 生产中
                               ──完工（分批）──▶ 已完工
                               按完工比例领料、释放预占、成品入库、归集材料成本 + 完工凭证
```

| 事件 | 凭证分录（简化） |
| --- | --- |
| 销售发货（收入） | 借：应收账款（含税）；贷：主营业务收入（不含税）、应交税费（销项税） |
| 销售发货（成本） | 借：主营业务成本；贷：存货（库存商品） |
| 销售收款 | 借：银行存款（或对应结算科目）；贷：应收账款 |
| 采购入库 | 借：存货（不含税）、应交税费（进项税）；贷：应付账款（含税） |
| 采购付款 | 借：应付账款；贷：银行存款 |
| 生产完工 | 借：存货（成品，按组件实际成本）；贷：存货（组件） |
| 盘亏 / 盘盈 | 借：存货调整 / 贷：存货（库存商品）；盘盈作相反分录 |
| 期初余额 | 借：银行存款、存货、应收账款等；贷：实收资本 / 应付账款等（金额不等时差额计入实收资本） |

---

## 6. AI 架构

```text
                 ┌────────────────────── AiController (/api/ai/**) ──────────────────────┐
                 │ POST /chat（SSE：meta → delta*N → done）  GET /insights /forecast /... │
                 └───────┬───────────────┬───────────────┬───────────────┬───────────────┘
                         │               │               │               │
                 AiAssistantService  AiInsightService  ForecastService  AiDraftService
                 意图路由 + 本地答数   规则+数据洞察     线性回归预测      四类文书模板
                 会话/消息持久化      严重级别+跳转     补货测算          事实取值
                         │               │               │               │
                         └───────────────┴───────┬───────┴───────────────┘
                                                 │ isOnline() ? 调用润色 : 直接返回本地结果
                                           AiGateway（OpenAI 兼容 /chat/completions）
```

- **本地引擎（默认）**：回答完全由 Java 代码基于当前租户数据计算生成，离线可用、数字精确、响应快、无额外成本。
- **云端增强（可选）**：配置 `LEEN_AI_API_KEY` 后，AI 助手会在提示词中携带经营快照（本月营收、待办、应收应付、库存预警、洞察摘要等），开放性问题由模型生成；文书由模型在事实底稿上润色。任何云端调用失败都会安全降级。
- **流式输出**：`AiController` 使用虚拟线程执行器把 `ChatResult` 分片为字符块，以 `event: delta` 推送，前端逐字渲染并带打字光标。
- **可解释性**：洞察带摘要与建议并跳转业务；预测给出方法与 R²；补货给出公式与理由；文书引用真实单号金额。

---

## 7. 非功能性设计

| 维度 | 做法 |
| --- | --- |
| 安全 | JWT + 无状态会话；方法级权限校验；BCrypt 密码；租户行级隔离；CORS 白名单；统一异常不泄露堆栈；AI 密钥仅通过环境变量注入 |
| 性能 | HikariCP 连接池；常用查询建索引；驾驶舱一次聚合；前端路由懒加载；Gzip 压缩；图表组件按需销毁；虚拟线程承载流式连接 |
| 可维护性 | 分层清晰、DTO 显式、状态机集中、错误信息面向业务人员可读 |
| 可移植性 | H2 / MySQL / PostgreSQL 切换仅改环境变量；前端构建产物可分离部署；容器镜像多阶段构建 |
| 可测试性 | 服务层可直接以 Spring Boot Test 驱动；接口全部经 JWT + OpenAPI 文档化；演示数据确定性生成便于断言 |
| 可观测性 | Actuator `health/info`；结构化启动日志；审计日志覆盖关键操作 |

---

## 8. 已知边界与路线图

### 8.1 当前边界（v1.0.0）

- 订单不支持分批发货与部分收货（整单发货/整单入库）；生产工单支持分批完工。
- 采购退货、销售退货、多币种、多计量单位、批次/序列号、成本核算方法切换尚未内置。
- 数据库迁移由 `ddl-auto=update` 维护，未集成 Flyway；生产环境建议自行引入。
- 审批流为固定状态机，未提供可视化流程设计器；报表为驾驶舱内置视图，未提供自定义报表设计器。
- 单元测试用例尚未随仓库完整交付（测试依赖已隔离在 `test` profile）。
- AI 助手以单租户数据为上下文，多轮上下文由“用户 + 会话”隔离；云端模式下未做逐用户的数据脱敏策略配置。

### 8.2 路线图

| 版本方向 | 计划内容 |
| --- | --- |
| v1.1 | 销售/采购分批发货与收货、退货单、Flyway 数据库迁移、核心业务单元测试与集成测试套件 |
| v1.2 | 审批流配置（多级审批、金额阈值）、消息通知（逾期、低库存、待办）、自定义报表 / 导出 |
| v1.3 | 多币种与汇率、多计量单位、批次与保质期、序列号追溯 |
| v1.4 | 开放平台：Webhook、事件总线、第三方连接器（电商订单同步、企业微信/钉钉通知） |
| v2.0 | 按业务域可选拆分微服务、多组织合并报表、可插拔 AI Agent（自动催收、自动补货下单建议） |

> 路线图会随社区反馈调整。欢迎通过 Issue 提出需求，或邮件至 **leen_wh@163.com** 洽谈定制与联合开发。

---

## 9. 交付物清单

| 类别 | 内容 |
| --- | --- |
| 源代码 | 后端（`src/`）、前端（`frontend/`）、脚本（`scripts/`）、容器（`Dockerfile`、`docker-compose.yml`）、CI（`.github/`） |
| 可执行产物 | `target/leen-erp.jar`（内置前端与演示数据，`java -jar` 即用） |
| 文档 | `README.md`、`docs/PRODUCT.md`、`docs/INSTALL.md`、`docs/USAGE.md`、`docs/EXTEND.md`、`docs/PROJECT.md` |
| 版本说明 | `CHANGELOG.md`、`docs/versions/v0.1.0.md`、`v0.5.0.md`、`v0.9.0.md`、`v1.0.0.md` |
| 宣传物料 | `docs/video/leen-erp-promo.mp4`（98 秒中文配音宣传视频）、`docs/video/storyboard.md`（分镜脚本与旁白台本）、`docs/video/audio/`（16 段旁白）、`docs/video/frames/`（16 帧静帧） |
| 图片素材 | `docs/screenshots/`（登录、驾驶舱、AI 助手、AI 文书、智能预测、销售订单与详情、采购、库存、工单、BOM、应收、应付、总账、关于、移动端） |
| 联系方式 | **leen_wh@163.com** |

# 扩展说明 · Leen ERP

本指南面向需要基于 Leen ERP 做二次开发、行业模块定制或 AI 能力扩展的开发者。读完后你将能够：按约定新增一个完整业务模块、扩展 AI 意图 / 洞察 / 文书、接入自己的大模型、正确使用多租户与权限、并在本地完成联调与发布。

---

## 1. 架构约定（先读）

### 1.1 模块化单体

后端按**业务域**分包（`sales`、`purchase`、`inventory`、`production`、`finance`、`masterdata`、`platform`、`ai`、`dashboard`），每个业务域内部自包含：

```text
com.leen.erp.sales/
├── SalesOrder.java              # JPA 实体（继承 BaseEntity）
├── SalesOrderLine.java          # 子实体
├── SalesOrderRepository.java    # Spring Data JPA 接口
├── SalesOrderService.java       # 领域服务：唯一业务入口（事务边界、状态机、跨域编排）
└── SalesOrderController.java    # REST 控制器：仅参数绑定、权限注解、委托服务
```

**约定**：

1. **跨模块只调用对方的 Service**（如销售服务调用 `InventoryService`、`LedgerService`、`FinanceService`），不直接操作对方 Repository。
2. **业务逻辑全部在 Service**，Controller 保持薄；请求/响应使用 Java `record` 作为 DTO（定义在 Service 或 Controller 内部）。
3. **事务边界在 Service**（`@Transactional`）；只读查询使用 `@Transactional(readOnly = true)`。
4. **状态机显式化**：状态字段用字符串常量（如 `DRAFT/CONFIRMED/SHIPPED/CANCELLED`），流转方法先校验当前状态，非法流转抛 `BizException.conflict(...)`。
5. **不跨模块做双向 JPA 关联**：实体间保存 ID 字段，由 Service 组装视图 DTO（如 `SalesOrderLine` 保存 `productId`，视图里带出 `sku/productName`）。这避免了懒加载与序列化陷阱，也为将来拆库拆服务留好余地。

### 1.2 公共基座

| 组件 | 位置 | 用法 |
| --- | --- | --- |
| `BaseEntity` | `common` | 所有实体继承它，自动获得 `id`、`tenantId`（Hibernate `@TenantId`）、`createdAt/updatedAt`、`createdBy/updatedBy`、`@PrePersist/@PreUpdate` 填充 |
| `TenantContext` | `common` | 当前请求租户；`JwtAuthenticationFilter` 从令牌或 `X-Tenant-Id` 写入，默认 `leen` |
| `ApiResponse<T>` | `common` | 统一响应体 `{code, message, data, timestamp}`；`ApiResponse.ok(data)` / `ApiResponse.error(code, msg)`。成功响应可直接返回视图对象，前端拦截器对两种形式都兼容 |
| `BizException` | `common` | 业务异常：`notFound(404)`、`conflict(409)`、`forbidden(403)`、`new BizException(msg)`（400）；由 `GlobalExceptionHandler` 统一转为 `ApiResponse.error` |
| `MoneyUtils` | `common` | 金额统一 `BigDecimal` + `setScale(2, HALF_UP)`；数量保留 4 位 |
| `SequenceService` | `platform.sequence` | 单据编号：`sequenceService.next("XX")` → `XX20261220-0001`，带数据库悲观锁防并发重号 |
| `AuditService` | `platform.audit` | 审计留痕：`auditService.log(module, action, targetType, targetId, summary[, detail])` |
| `SecurityUtils` | `security` | `currentUsername()` 等当前登录人信息 |

### 1.3 权限

- 权限码定义在 `Role.ALL_PERMISSIONS`（15 项，如 `sales:view`、`sales:manage`、`ai:use`、`system:manage`）；预置角色与权限映射在 `Role` 枚举。
- 后端：Controller 方法上使用 `@PreAuthorize("hasAuthority('xxx:view')")`。
- 前端：菜单在 `frontend/src/router/nav.ts` 声明 `permission`，路由在 `frontend/src/router/index.ts` 声明 `meta.permission`，按钮使用 `auth.can('xxx:manage')`。
- **新增权限码**：在 `Role.ALL_PERMISSIONS` 中追加，并把权限码分配到对应角色；否则只有 ADMIN（`*`）可见。

### 1.4 数据库与多租户

- 默认 H2 文件库（`MODE=MySQL`），JPA `ddl-auto=update` 自动建表；MySQL / PostgreSQL 通过环境变量切换。
- 多租户：所有继承 `BaseEntity` 的实体自动带 `tenant_id`，Hibernate 在查询时自动追加租户条件、写入时自动赋值，**业务代码无需手写租户过滤**。
- 索引：在 `@Table(indexes = ...)` 上声明常用查询索引（参考 `StockMovement`、`AuditLog`）。

---

## 2. 新增一个业务模块（以「费用报销」为例）

假设要新增 `expense` 模块：员工提交报销单 → 审批 → 付款 → 生成费用凭证。按下面 7 步完成。

### 第 1 步：实体与 Repository

```java
package com.leen.erp.expense;

@Getter @Setter
@Entity
@Table(name = "exp_expense_claim", indexes = {
        @Index(name = "idx_expense_status", columnList = "status"),
        @Index(name = "idx_expense_claimant", columnList = "claimant")
})
public class ExpenseClaim extends BaseEntity {
    @Column(name = "claim_no", nullable = false, length = 32, unique = true)
    private String claimNo;
    @Column(nullable = false, length = 64)
    private String claimant;
    @Column(nullable = false, length = 64)
    private String category;              // TRAVEL / OFFICE / MARKETING ...
    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;
    @Column(nullable = false, length = 16)
    private String status = "DRAFT";      // DRAFT / APPROVED / PAID / CANCELLED
    @Column(length = 500)
    private String remark;
}

public interface ExpenseClaimRepository extends JpaRepository<ExpenseClaim, Long> {
    List<ExpenseClaim> findAllByOrderByIdDesc();
}
```

### 第 2 步：Service（事务、状态机、跨模块编排）

```java
@Service
@RequiredArgsConstructor
public class ExpenseClaimService {
    private final ExpenseClaimRepository repository;
    private final SequenceService sequenceService;
    private final LedgerService ledgerService;      // 跨模块：只调用对方 Service
    private final AuditService auditService;

    @Transactional
    public ClaimView create(ClaimRequest request) {           // record ClaimRequest(...)
        // 1. 参数校验（业务规则）→ BizException
        // 2. 生成单号
        ExpenseClaim claim = new ExpenseClaim();
        claim.setClaimNo(sequenceService.next("EX"));
        // ... 拷贝字段
        repository.save(claim);
        auditService.log("费用管理", "提交报销单", "EXPENSE", claim.getId(), "报销单 " + claim.getClaimNo() + " 金额 " + claim.getAmount());
        return toView(claim);
    }

    @Transactional
    public ClaimView approve(Long id) {
        ExpenseClaim claim = repository.findById(id).orElseThrow(() -> BizException.notFound("报销单不存在"));
        if (!"DRAFT".equals(claim.getStatus())) throw BizException.conflict("只有草稿状态的报销单可以审批");
        claim.setStatus("APPROVED");
        // 生成费用凭证（调用记账服务；内部会校验借贷平衡）
        ledgerService.post(LocalDate.now(), "EXPENSE_CLAIM", claim.getId(), claim.getClaimNo(),
                "报销单 " + claim.getClaimNo() + " 审批通过",
                List.of(new LedgerService.Line(Account.ADJUST, claim.getAmount(), BigDecimal.ZERO, "费用暂估计入存货调整"),
                        new LedgerService.Line(Account.BANK, BigDecimal.ZERO, claim.getAmount(), "待付款")));
        auditService.log("费用管理", "审批报销单", "EXPENSE", id, "审批通过 " + claim.getClaimNo());
        return toView(claim);
    }

    @Transactional(readOnly = true)
    public List<ClaimView> list(String status) { /* 过滤 + 映射视图 */ }

    public record ClaimRequest(@NotNull BigDecimal amount, @NotBlank String category, @NotBlank String claimant, String remark) {}
    public record ClaimView(Long id, String claimNo, String claimant, String category, BigDecimal amount, String status, String remark) {
    }
}
```

> **参考模板**：`SalesOrderService` 是最完整的范本（主子表、金额计算、事务、跨模块调用、视图组装、请求记录类）。`InventoryService` 是库存口径的范本（预占/释放/出库/入库/调整/调拨）。

### 第 3 步：Controller

```java
@RestController
@RequestMapping("/api/expense/claims")
@RequiredArgsConstructor
public class ExpenseClaimController {
    private final ExpenseClaimService service;

    @GetMapping
    @PreAuthorize("hasAuthority('expense:view')")
    public List<ExpenseClaimService.ClaimView> list(@RequestParam(required = false) String status) {
        return service.list(status);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('expense:manage')")
    public ExpenseClaimService.ClaimView create(@Valid @RequestBody ExpenseClaimService.ClaimRequest request) {
        return service.create(request);
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('expense:manage')")
    public ExpenseClaimService.ClaimView approve(@PathVariable Long id) {
        return service.approve(id);
    }
}
```

### 第 4 步：注册权限码

1. `security/Role.java` 的 `ALL_PERMISSIONS` 追加 `"expense:view"`、`"expense:manage"`；
2. 为需要的角色在各自 `List.of(...)` 中加入（如 `FINANCE`、`ADMIN` 自动拥有 `*`）。

### 第 5 步：前端 API 与类型

```ts
// frontend/src/types/index.ts
export interface ExpenseClaim { id: number; claimNo: string; claimant: string; category: string; amount: number; status: string; remark?: string }

// frontend/src/api/erp.ts
export const expenseApi = {
  list: (params: { status?: string } = {}) => http.get<ExpenseClaim[]>('/expense/claims', clean(params)),
  create: (data: any) => http.post<ExpenseClaim>('/expense/claims', data),
  approve: (id: number) => http.post<ExpenseClaim>(`/expense/claims/${id}/approve`)
}
```

### 第 6 步：前端页面与路由

1. 在 `frontend/src/views/expense/ExpenseClaims.vue` 新建页面：复用 `PageHeader`、`StatCard`、`StatusTag`、`.app-card`、`.filter-pills`、`.el-table`、`.el-drawer`、`.el-dialog` 等既有组件与样式（参考 `views/sales/SalesOrders.vue`）。
2. 在 `router/index.ts` 的子路由中注册：

```ts
{ path: 'expense/claims', component: () => import('@/views/expense/ExpenseClaims.vue'),
  meta: { title: '费用报销', group: '员工与费用', permission: 'expense:view' } }
```

3. 在 `router/nav.ts` 的 `navGroups` 中加一个菜单项（同 `permission`）。侧边栏会自动按权限过滤显示。
4. 如需在状态标签中显示新的状态，在 `utils/format.ts` 的 `STATUS_MAP` 中补充一条 `{ label, tone }`。

### 第 7 步：演示数据与审计（可选）

- 在 `demo/DemoDataInitializer` 中按需追加种子数据（注意演示数据只在首次空库启动时执行）。
- 关键操作调用 `auditService.log(...)`，即可在「操作审计」中按模块筛选查看。

> **提示**：不需要手工写 DDL；启动应用后 `ddl-auto=update` 会自动建表。若用于生产，建议改用 Flyway 管理迁移脚本。

---

## 3. 扩展 AI 能力

### 3.1 接入自己的大模型

`AiGateway` 采用 **OpenAI 兼容协议**（`POST {baseUrl}/chat/completions`），只需改环境变量即可切换供应商：

| 供应商 | `LEEN_AI_BASE_URL` | `LEEN_AI_MODEL` 示例 |
| --- | --- | --- |
| DeepSeek（默认） | `https://api.deepseek.com` | `deepseek-chat` / `deepseek-reasoner` |
| 通义千问（兼容模式） | `https://dashscope.aliyuncs.com/compatible-mode/v1` | `qwen-plus` |
| OpenAI | `https://api.openai.com/v1` | `gpt-4o-mini` |
| 本地 Ollama / vLLM | `http://localhost:11434/v1` | `qwen2.5:7b` 等 |
| 企业私有网关 | 网关地址 | 网关模型名 |

更换协议（如非 OpenAI 兼容接口）：只需改写 `AiGateway.chat(...)` 一个方法；其他 AI 服务都通过 `AiGateway` 与 `isOnline()` / `mode()` / `providerLabel()` 交互：

- `isOnline()`：是否配置了 API Key；
- `mode()`：`CLOUD` 或 `LOCAL`（前端展示用）；
- `providerLabel()`：展示的引擎名；
- 调用失败抛 `AiProviderException`，各服务捕获后自动降级为本地引擎结果。

### 3.2 新增 AI 洞察

`AiInsightService.insights()` 汇总各规则方法返回的 `AiInsight` 记录：

```java
public record AiInsight(String id, String severity, String type, String categoryLabel, String title,
                        String summary, String metric, String suggestion, String actionPath, String actionLabel) {}
```

新增一条洞察的步骤：

1. 在 `AiInsightService` 中写一个私有方法，从 Repository 查询真实数据并计算指标（金额统一 `MoneyUtils` 格式化，如 `"¥61,676.90"`）；
2. 构造 `AiInsight` 时给出：唯一 `id`、`severity`（`CRITICAL/HIGH/MEDIUM/LOW/INFO`）、`categoryLabel`（如“财务风险”“库存运营”）、`title`、`summary`（带具体客户/单据/数量）、`metric`（醒目的关键数字）、`suggestion`（可执行动作）、`actionPath`（前端业务路由，如 `/finance/receivables`）与 `actionLabel`；
3. 在 `insights()` 的列表中加入该方法的返回值。

前端 `Dashboard.vue` 与 `AiAssistant.vue` 会自动消费新洞察（驾驶舱展示前 3 条并可点击跳转，助手在“经营健康”类问题中引用全部洞察），无需改前端。

### 3.3 新增 AI 助手意图

`AiAssistantService` 的处理流程：分类意图 → 本地确定性答案（真实数据）→ 若 `AiGateway.isOnline()` 则附带经营快照调用大模型 → 保存会话与消息。

- 意图枚举、关键词路由与 `suggestions(intent)` 追问建议都在 `AiAssistantService` 中；
- 新增意图：增加枚举值、在分类逻辑中加入关键词、实现一个 `answerXxx(...)` 返回 `AiAnswer(content, provider, mode, suggestions)`；
- 回答内容使用 Markdown（表格、列表、加粗），数字必须来自真实查询；
- 云端模式下，系统提示由经营快照（`buildContext()`）构成，可按需追加你的业务规则。

### 3.4 新增 AI 文书类型

`AiDraftService` 中已实现 `DUNNING / SALES_FOLLOWUP / PURCHASE_REMINDER / ORDER_SUMMARY`：

1. 在 `generate(type, targetId, tone)` 的分支中为新增类型准备**事实底稿**（`LocalDraft(subject, body, targetLabel)`），金额/单号/日期/天数从实体取值，保证零误差；
2. 当配置了大模型时，把底稿交给 `AiGateway.chat(systemPrompt, userPrompt)` 做语气与表达润色，并强调“不得修改事实数字”；
3. 在 `draftOptions()` 中为新类型提供可选目标列表，并在前端 `views/ai/AiDrafts.vue` 的 `types` 数组与 `optionKey` 中登记。

### 3.5 调整预测 / 补货参数

- 预测：`ForecastService.salesForecast()` 使用近 6 个月已确认收入做最小二乘线性回归，并计算 80% 置信区间与 R²。替换为指数平滑、ARIMA 或季节模型时，只需保持 `SalesForecast` 返回结构不变。
- 补货：`ForecastService.replenishment()` 使用近 30 天出库速度、`leen.ai.lead-time-days`（默认 7）、`leen.ai.cover-days`（默认 14）。可在 `AiProperties` 中新增参数并在此处使用。

---

## 4. 前端开发规范

### 4.1 目录结构

```text
frontend/src/
├── api/http.ts        # Axios 实例：JWT 注入、租户头、统一解包与错误提示、401 跳转
├── api/erp.ts         # 按模块聚合的接口函数（含 AI SSE 流式封装 chatStream）
├── types/index.ts     # 与后端视图 DTO 对齐的 TypeScript 类型
├── stores/auth.ts     # Pinia：token / user / can(permission) / login / logout
├── router/            # nav.ts 菜单定义、index.ts 路由与守卫
├── layouts/AppLayout.vue
├── components/        # PageHeader / StatCard / StatusTag / BaseChart / AiMarkdown / BrandMark
├── utils/             # format.ts（金额、日期、状态映射）、markdown.ts（marked + DOMPurify）
├── styles/index.css   # 设计令牌与全部组件样式（按页面分节）
└── views/             # 业务页面（ai / sales / purchase / inventory / production / finance / masterdata / system）
```

### 4.2 约定

- **接口调用**：只用 `api/erp.ts` 中的函数；`http.get/post/put/delete` 返回的已是解包后的业务数据；错误由拦截器统一 `ElMessage.error`，页面 `catch` 中无需重复提示。
- **权限控制**：`const canManage = computed(() => auth.can('xxx:manage'))`，仅用于控制按钮显隐；真正的安全边界在后端。
- **样式**：优先复用 `.app-card`、`.toolbar`、`.filter-pills`、`.summary-strip/.mini-stat`、`.grid-12/.col-*`、`.detail-kv`、`.timeline-box`、`.line-editor`、`.type-grid`、`.doc-layout` 等既有类；新样式加到 `styles/index.css` 对应分节，颜色使用 CSS 变量（`var(--primary)`、`var(--ink)` 等）。
- **状态文案**：统一用 `<StatusTag :status="row.status" />` 与 `statusInfo()`，新增状态在 `STATUS_MAP` 中补充。
- **金额与数量**：展示用 `yuan()` / `compactMoney()` / `money()` / `qty()` / `percent()`（`utils/format.ts`），保持千分位与小数位一致。
- **图表**：使用 `BaseChart.vue`（ECharts 封装，自动 resize 与销毁），传入 `option` 与 `height`。
- **AI 回答渲染**：统一使用 `AiMarkdown.vue`（marked 解析 + DOMPurify 清洗），不要直接 `v-html` 原始内容。
- **响应式**：页面根节点直接返回内容（外层由布局的 `.page-container` 包裹）；栅格用 `.grid-12` + `.col-*`，依赖内置断点自动折叠。

### 4.3 联调与构建

```bash
cd frontend
npm run dev          # 开发：5173，已代理 /api → 8080
npm run typecheck    # vue-tsc 类型检查（提交前建议执行）
npm run build        # 产物 dist/
```

前端改动要进入单 JAR：把 `frontend/dist` 复制到 `src/main/resources/static/` 后重新 `mvn package`，或直接运行 `bash scripts/build.sh`。

---

## 5. 测试、发布与版本

### 5.1 测试

- 单元测试 / 集成测试依赖位于 Maven `test` profile（避免日常打包拉取测试库）：`mvn -Ptest test`。
- 推荐优先为**库存口径**（预占/释放/移动加权平均）、**订单状态机**、**凭证借贷平衡**、**授信校验**编写测试。
- 接口冒烟：`curl http://localhost:8080/actuator/health`、Swagger UI `/swagger-ui.html`，或用演示账号调用 `/api/dashboard/overview` 核对关键指标。

### 5.2 发布流程

1. 更新 `pom.xml` 的 `<version>`、`application.yml` 中 `info.app.version` 与 `leen.app.version`、`frontend/package.json` 的版本号；
2. 在 `CHANGELOG.md` 顶部新增版本条目，并在 `docs/versions/` 新建 `vX.Y.Z.md`（包含定位、新增、优化、修复、升级说明）；
3. 同步更新 `About.vue` 中的版本历程（可选）；
4. 执行 `bash scripts/build.sh`，确认 `target/leen-erp.jar` 可启动且关键页面正常；
5. 提交代码并打标签：`git tag -a vX.Y.Z -m "Leen ERP vX.Y.Z" && git push origin release-1.0.0 --tags`；
6. 在 GitHub Releases 上传 JAR，粘贴版本说明。

### 5.3 版本号约定

- **主版本**：不兼容的接口/数据模型调整；
- **次版本**：向后兼容的新模块、新 AI 能力；
- **修订号**：缺陷修复与小优化。

---

## 6. 常见扩展问题

**Q：新增实体后表没有自动创建？**
确认实体位于 `com.leen.erp` 包下并被 `@Entity` 注解；`ddl-auto` 是否为 `update`；查看启动日志中的 Hibernate DDL 输出。

**Q：新接口调用返回 403？**
检查 Controller 上的 `@PreAuthorize` 权限码是否已加入 `Role.ALL_PERMISSIONS`，并确认当前角色拥有该权限（重新登录以刷新令牌中的权限列表）。

**Q：新页面菜单不显示？**
检查 `nav.ts` 中 `permission` 与当前用户权限是否匹配；`router/index.ts` 是否注册了组件路径；`meta.group` 与 `meta.title` 是否填写。

**Q：大模型调用超时或报错？**
查看后端日志中的 `AiProviderException`，确认 `LEEN_AI_BASE_URL`、`LEEN_AI_MODEL`、`LEEN_AI_API_KEY` 与网络连通性；超时时间由 `leen.ai.timeout-seconds` 控制。失败时系统会自动降级到本地引擎，不影响功能可用性。

**Q：如何把某个业务域名拆成独立微服务？**
由于跨模块只通过 Service 接口调用、实体间无跨模块关联，可把目标域整体复制为独立 Spring Boot 应用，将原 Service 调用替换为 REST/Feign 客户端；单据编号与租户上下文可继续复用同一套实现。建议在单体规模确实成为瓶颈后再拆。

---

需要架构评审或定制开发支持，欢迎联系：**leen_wh@163.com**。

package com.leen.erp.ai;

import com.leen.erp.common.BizException;
import com.leen.erp.common.MoneyUtils;
import com.leen.erp.finance.FinanceService;
import com.leen.erp.masterdata.Partner;
import com.leen.erp.masterdata.PartnerRepository;
import com.leen.erp.purchase.PurchaseOrderService;
import com.leen.erp.sales.SalesOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * AI 业务文书：所有数字来自真实单据，先由确定性模板生成事实底稿，可选再由大模型润色表达。
 */
@Service
@RequiredArgsConstructor
public class AiDraftService {
    private static final Set<String> TYPES = Set.of("DUNNING", "SALES_FOLLOWUP", "PURCHASE_REMINDER", "ORDER_SUMMARY");
    private static final Set<String> TONES = Set.of("PROFESSIONAL", "WARM", "CONCISE");
    private final FinanceService financeService;
    private final PartnerRepository partnerRepository;
    private final SalesOrderService salesOrderService;
    private final PurchaseOrderService purchaseOrderService;
    private final AiGateway aiGateway;

    public DraftResult generate(String type, Long targetId, String tone) {
        if (!TYPES.contains(type)) {
            throw new BizException("不支持的文书类型");
        }
        String safeTone = StringUtils.hasText(tone) && TONES.contains(tone) ? tone : "PROFESSIONAL";
        LocalDraft draft = switch (type) {
            case "DUNNING" -> dunning(targetId, safeTone);
            case "SALES_FOLLOWUP" -> salesFollowup(targetId, safeTone);
            case "PURCHASE_REMINDER" -> purchaseReminder(targetId, safeTone);
            default -> orderSummary(targetId, safeTone);
        };
        if (aiGateway.isOnline()) {
            try {
                String polished = aiGateway.chat(draftSystemPrompt(), buildPolishPrompt(type, safeTone, draft));
                return new DraftResult(type, draft.subject(), polished, aiGateway.providerLabel(), "CLOUD", draft.targetLabel(), LocalDateTime.now());
            } catch (AiGateway.AiProviderException ignored) {
                // 降级为本地高质量模板
            }
        }
        return new DraftResult(type, draft.subject(), draft.body(), "Leen 智能引擎", "LOCAL", draft.targetLabel(), LocalDateTime.now());
    }

    private LocalDraft dunning(Long targetId, String tone) {
        List<FinanceService.ReceivableView> all = financeService.receivables(null, null).stream()
                .filter(r -> r.remainingAmount().signum() > 0).toList();
        if (all.isEmpty()) {
            throw new BizException("当前没有未结清的应收单，无需催款");
        }
        FinanceService.ReceivableView ar;
        if (targetId != null) {
            ar = all.stream().filter(r -> r.id().equals(targetId)).findFirst().orElseThrow(() -> BizException.notFound("应收单不存在或已结清"));
        } else {
            ar = all.stream().sorted(Comparator.comparingInt(FinanceService.ReceivableView::overdueDays).reversed()
                    .thenComparing(FinanceService.ReceivableView::remainingAmount, Comparator.reverseOrder())).findFirst().orElseThrow();
        }
        Partner customer = partnerRepository.findById(ar.customerId()).orElse(null);
        String contact = customer != null && StringUtils.hasText(customer.getContactName()) ? customer.getContactName() : "财务负责人";
        boolean overdue = ar.overdueDays() > 0;
        String subject = overdue ? "关于「" + ar.sourceNo() + "」货款的催收函" : "关于「" + ar.sourceNo() + "」货款的付款提醒";
        StringBuilder sb = new StringBuilder();
        sb.append("尊敬的").append(ar.customerName()).append(" · ").append(contact).append("：\n\n");
        if (overdue) {
            sb.append("您好！感谢贵司一直以来对我们的信任与支持。经财务核对，贵司下述货款已到期，特此函告：\n\n");
        } else {
            sb.append("您好！感谢贵司一直以来的合作。为便于双方财务安排，现将即将到期的货款信息提醒如下：\n\n");
        }
        sb.append("| 项目 | 内容 |\n| --- | --- |\n");
        sb.append("| 关联单据 | ").append(ar.sourceNo()).append(" |\n");
        sb.append("| 应收单号 | ").append(ar.arNo()).append(" |\n");
        sb.append("| 发票日期 | ").append(ar.invoiceDate()).append(" |\n");
        sb.append("| 到期日期 | ").append(ar.dueDate()).append(" |\n");
        sb.append("| 应收金额 | ¥").append(MoneyUtils.money(ar.amount())).append(" |\n");
        if (ar.paidAmount().signum() > 0) {
            sb.append("| 已收金额 | ¥").append(MoneyUtils.money(ar.paidAmount())).append(" |\n");
        }
        sb.append("| **尚欠金额** | **¥").append(MoneyUtils.money(ar.remainingAmount())).append("** |\n");
        if (overdue) {
            sb.append("| 逾期天数 | ").append(ar.overdueDays()).append(" 天 |\n");
        }
        sb.append("\n");
        if ("CONCISE".equals(tone)) {
            sb.append("请于收到本函后 3 个工作日内安排支付上述款项。如已付款，请将付款凭证回复本邮件，以便我们及时核销。\n\n");
        } else if ("WARM".equals(tone)) {
            sb.append("我们理解贵司在资金安排上可能有自己的节奏。如近期付款存在困难，欢迎随时与我们沟通，我们可以共同商议一个双方都可接受的付款安排。也请您在方便时于 5 个工作日内协助处理；若已完成付款，请忽略本提醒，并将付款凭证回复给我们以便核销。\n\n");
        } else {
            sb.append("请贵司于收到本函之日起 5 个工作日内将上述款项支付至我司账户。逾期未付的，我司将按合同约定暂停后续发货并保留追究相关责任的权利。如贵司已完成付款，请将银行回单回复本邮件，以便我们及时核销。\n\n");
        }
        sb.append("顺颂商祺！\n\n");
        sb.append("Leen ERP 财务部\n\n联系人：[请填写联系人]　联系电话：[请填写电话]");
        return new LocalDraft(subject, sb.toString(), ar.customerName() + " · " + ar.arNo());
    }

    private LocalDraft salesFollowup(Long targetId, String tone) {
        List<Partner> customers = partnerRepository.findAll().stream()
                .filter(p -> "ACTIVE".equals(p.getStatus()) && ("CUSTOMER".equals(p.getType()) || "BOTH".equals(p.getType()))).toList();
        if (customers.isEmpty()) {
            throw new BizException("请先维护客户资料");
        }
        Partner customer;
        if (targetId != null) {
            customer = customers.stream().filter(p -> p.getId().equals(targetId)).findFirst().orElseThrow(() -> BizException.notFound("客户不存在或已停用"));
        } else {
            customer = customers.get(0);
        }
        List<SalesOrderService.SalesOrderView> orders = salesOrderService.list(null, null, customer.getId());
        List<SalesOrderService.SalesOrderView> activeOrders = orders.stream().filter(o -> !"CANCELLED".equals(o.status())).toList();
        String contact = StringUtils.hasText(customer.getContactName()) ? customer.getContactName() : "负责人";
        String subject = "感谢信赖｜" + customer.getName() + " 近期合作回顾与专属服务建议";
        StringBuilder sb = new StringBuilder();
        sb.append("尊敬的").append(customer.getName()).append(" · ").append(contact).append("：\n\n");
        sb.append("您好！感谢贵司一直以来的信任与合作。我们整理了近期的合作情况，并向您做一次简要汇报：\n\n");
        if (activeOrders.isEmpty()) {
            sb.append("我们注意到目前双方尚未产生新的订单，期待有机会继续为贵司提供服务。结合贵司所在行业，我们可安排一次 30 分钟的需求沟通，了解您当前在采购、库存或交付上的重点。\n\n");
        } else {
            sb.append("| 订单号 | 下单日期 | 金额（含税） | 状态 |\n| --- | --- | ---: | --- |\n");
            BigDecimal total = BigDecimal.ZERO;
            for (SalesOrderService.SalesOrderView o : activeOrders.stream().limit(5).toList()) {
                total = total.add(o.totalAmount());
                sb.append("| ").append(o.orderNo()).append(" | ").append(o.orderDate()).append(" | ¥").append(MoneyUtils.money(o.totalAmount()))
                        .append(" | ").append(statusLabel(o.status())).append(" |\n");
            }
            sb.append("\n截至目前，双方有效订单合计 **¥").append(MoneyUtils.money(total)).append("**。\n\n");
            List<SalesOrderService.SalesOrderView> shipped = orders.stream().filter(o -> "SHIPPED".equals(o.status())).toList();
            if (!shipped.isEmpty()) {
                SalesOrderService.SalesOrderView latest = shipped.get(0);
                String topProduct = latest.lines().stream().max(Comparator.comparing(SalesOrderService.LineView::amount))
                        .map(SalesOrderService.LineView::productName).orElse("近期采购商品");
                long days = Math.max(0, ChronoUnit.DAYS.between(latest.shippedDate(), LocalDate.now()));
                sb.append("我们注意到贵司最近一次收货是在 ").append(latest.shippedDate()).append("（约 ").append(days).append(" 天前），其中「")
                        .append(topProduct).append("」是重点采购商品。考虑到贵司的业务节奏，建议提前评估下一批补货计划，我们可以协助预留库存并锁定交期。\n\n");
            }
            sb.append("如贵司在用的商品需要补充，或希望了解同系列其他产品与年度服务方案，回复本邮件告知大致数量与交期即可，我们将第一时间为您准备专属报价。\n\n");
        }
        if ("CONCISE".equals(tone)) {
            sb.append("期待您的回复，祝商祺！\n\n");
        } else {
            sb.append("再次感谢您的信任。期待继续为贵司创造价值，祝业务蒸蒸日上！\n\n");
        }
        sb.append("Leen ERP 客户成功团队\n\n联系人：[请填写联系人]　联系电话：[请填写电话]");
        return new LocalDraft(subject, sb.toString(), customer.getName());
    }

    private LocalDraft purchaseReminder(Long targetId, String tone) {
        List<PurchaseOrderService.PurchaseOrderView> confirmed = purchaseOrderService.list("CONFIRMED", null, null);
        if (confirmed.isEmpty() && targetId == null) {
            throw new BizException("当前没有已确认待收货的采购订单，无需催货");
        }
        PurchaseOrderService.PurchaseOrderView po;
        if (targetId != null) {
            po = purchaseOrderService.get(targetId);
            if (!"CONFIRMED".equals(po.status()) && !"DRAFT".equals(po.status())) {
                throw new BizException("该采购单已收货或已取消，无需催货");
            }
        } else {
            po = confirmed.get(0);
        }
        Partner supplier = partnerRepository.findById(po.supplierId()).orElse(null);
        String contact = supplier != null && StringUtils.hasText(supplier.getContactName()) ? supplier.getContactName() : "销售/跟单负责人";
        boolean overdue = po.expectedDate() != null && po.expectedDate().isBefore(LocalDate.now());
        String subject = "关于采购订单「" + po.orderNo() + "」" + (overdue ? "逾期交货" : "交货进度") + "的沟通函";
        StringBuilder sb = new StringBuilder();
        sb.append("尊敬的").append(po.supplierName()).append(" · ").append(contact).append("：\n\n");
        sb.append("您好！感谢贵司一直以来对我司采购工作的支持。现就采购订单「").append(po.orderNo()).append("」的交货进度与贵司确认如下：\n\n");
        sb.append("| 项目 | 内容 |\n| --- | --- |\n");
        sb.append("| 采购订单 | ").append(po.orderNo()).append(" |\n");
        sb.append("| 下单日期 | ").append(po.orderDate()).append(" |\n");
        sb.append("| 约定到货日期 | ").append(po.expectedDate() == null ? "未约定" : po.expectedDate()).append(" |\n");
        if (overdue) {
            sb.append("| 当前状态 | **已逾期 ").append(ChronoUnit.DAYS.between(po.expectedDate(), LocalDate.now())).append(" 天** |\n");
        }
        sb.append("| 订单金额 | ¥").append(MoneyUtils.money(po.totalAmount())).append(" |\n\n");
        sb.append("**采购明细**\n\n| 物料 | 数量 |\n| --- | ---: |\n");
        for (PurchaseOrderService.LineView line : po.lines()) {
            sb.append("| ").append(line.productName()).append("（").append(line.sku()).append("） | ").append(line.quantity().stripTrailingZeros().toPlainString())
                    .append(" ").append(line.unit() == null ? "" : line.unit()).append(" |\n");
        }
        sb.append("\n");
        if (overdue) {
            sb.append("上述物料已超过约定交期，可能影响我司生产与客户交付计划。请贵司优先安排发货，并在 **1 个工作日内** 回复以下信息：预计发货日期、物流单号，以及是否存在缺料或产能问题。\n\n");
        } else {
            sb.append("为确保我司生产与交付计划顺利衔接，请贵司协助确认当前备货进度及预计发货日期，并在发货后及时提供物流单号。\n\n");
        }
        if ("WARM".equals(tone)) {
            sb.append("我们理解实际执行中可能遇到各种情况，如贵司在备货或物流上需要协调，请随时告知，我们会尽力配合。\n\n");
        } else if ("CONCISE".equals(tone)) {
            sb.append("请于今日内回复预计发货日期与物流信息，谢谢。\n\n");
        } else {
            sb.append("如未能按约定交期履约，请提前书面说明原因及补救方案；由此产生的延误责任将按双方合同条款处理。\n\n");
        }
        sb.append("顺颂商祺！\n\nLeen ERP 采购部\n\n联系人：[请填写联系人]　联系电话：[请填写电话]");
        return new LocalDraft(subject, sb.toString(), po.supplierName() + " · " + po.orderNo());
    }

    private LocalDraft orderSummary(Long targetId, String tone) {
        SalesOrderService.SalesOrderView order;
        if (targetId != null) {
            order = salesOrderService.get(targetId);
        } else {
            List<SalesOrderService.SalesOrderView> orders = salesOrderService.list(null, null, null);
            if (orders.isEmpty()) {
                throw new BizException("当前没有销售订单");
            }
            order = orders.get(0);
        }
        String subject = "销售订单「" + order.orderNo() + "」交接与执行摘要";
        StringBuilder sb = new StringBuilder();
        sb.append("### 订单概览\n\n");
        sb.append("- **订单号**：").append(order.orderNo()).append("\n");
        sb.append("- **客户**：").append(order.customerName()).append("（").append(order.customerCode()).append("）\n");
        sb.append("- **当前状态**：").append(statusLabel(order.status())).append("\n");
        sb.append("- **下单 / 交货日期**：").append(order.orderDate()).append(" / ").append(order.deliveryDate() == null ? "未约定" : order.deliveryDate()).append("\n");
        sb.append("- **发货仓库**：").append(order.warehouseName()).append("\n");
        sb.append("- **销售负责人**：").append(order.salesperson() == null ? "-" : order.salesperson()).append("\n\n");
        sb.append("### 商品明细\n\n| 商品 | 数量 | 含税单价 | 含税金额 |\n| --- | ---: | ---: | ---: |\n");
        for (SalesOrderService.LineView line : order.lines()) {
            sb.append("| ").append(line.productName()).append("（").append(line.sku()).append("） | ").append(line.quantity().stripTrailingZeros().toPlainString())
                    .append(" | ¥").append(MoneyUtils.money(line.unitPrice())).append(" | ¥").append(MoneyUtils.money(line.amount())).append(" |\n");
        }
        sb.append("\n### 金额与下一步\n\n");
        sb.append("- 含税金额 **¥").append(MoneyUtils.money(order.totalAmount())).append("**，不含税 ¥").append(MoneyUtils.money(order.netAmount()))
                .append("，税额 ¥").append(MoneyUtils.money(order.taxAmount())).append("\n");
        if ("SHIPPED".equals(order.status())) {
            sb.append("- 已于 ").append(order.shippedDate()).append(" 发货，销售成本 ¥").append(MoneyUtils.money(order.costAmount()))
                    .append("，毛利 ¥").append(MoneyUtils.money(order.grossProfit())).append("。下一步：财务跟进应收与回款核销。\n");
        } else if ("CONFIRMED".equals(order.status())) {
            sb.append("- 订单已确认并预占库存，请仓库安排拣货发运；发货后将自动生成应收与收入凭证。\n");
        } else if ("DRAFT".equals(order.status())) {
            sb.append("- 订单仍为草稿，请核对价格、交期与客户授信后执行确认；确认时会预占库存。\n");
        } else {
            sb.append("- 订单已取消，预占库存已释放，无需后续操作。\n");
        }
        if (StringUtils.hasText(order.remark())) {
            sb.append("- 备注：").append(order.remark()).append("\n");
        }
        return new LocalDraft(subject, sb.toString(), order.customerName() + " · " + order.orderNo());
    }

    public DraftOptions draftOptions() {
        List<Option> receivables = financeService.receivables(null, null).stream()
                .filter(r -> r.remainingAmount().signum() > 0)
                .sorted(Comparator.comparingInt(FinanceService.ReceivableView::overdueDays).reversed()
                        .thenComparing(FinanceService.ReceivableView::remainingAmount, Comparator.reverseOrder()))
                .limit(30)
                .map(r -> new Option(r.id(), r.customerName() + " · " + r.arNo(),
                        "未收 ¥" + MoneyUtils.money(r.remainingAmount()) + " · 到期 " + r.dueDate()
                                + (r.overdueDays() > 0 ? " · 已逾期 " + r.overdueDays() + " 天" : " · 未到期"),
                        r.overdueDays() > 0 ? "已逾期" : "未到期"))
                .toList();
        List<Option> customers = partnerRepository.findAll().stream()
                .filter(p -> "ACTIVE".equals(p.getStatus()) && ("CUSTOMER".equals(p.getType()) || "BOTH".equals(p.getType())))
                .limit(50)
                .map(p -> new Option(p.getId(), p.getName(), p.getCode() + " · " + (p.getContactName() == null ? "暂无联系人" : p.getContactName()) + " · 评级 " + p.getRating(), p.getRating() + " 级"))
                .toList();
        List<Option> purchases = purchaseOrderService.list("CONFIRMED", null, null).stream()
                .limit(30)
                .map(p -> new Option(p.id(), p.supplierName() + " · " + p.orderNo(),
                        "金额 ¥" + MoneyUtils.money(p.totalAmount()) + " · 约定到货 " + (p.expectedDate() == null ? "未约定" : p.expectedDate()),
                        p.expectedDate() != null && p.expectedDate().isBefore(LocalDate.now()) ? "已逾期" : "待到货"))
                .toList();
        List<Option> salesOrders = salesOrderService.list(null, null, null).stream()
                .limit(30)
                .map(o -> new Option(o.id(), o.customerName() + " · " + o.orderNo(),
                        "¥" + MoneyUtils.money(o.totalAmount()) + " · " + o.orderDate() + " · " + statusLabel(o.status()), statusLabel(o.status())))
                .toList();
        return new DraftOptions(receivables, customers, purchases, salesOrders);
    }

    private String draftSystemPrompt() {
        return "你是 Leen ERP 的专业商务文书助手。请在不改变事实、数字、日期、单据号和表格结构的前提下，对用户提供的文书初稿进行语言润色，使其更符合指定语气、更清晰有礼、更具行动推动力。"
                + "只输出润色后的完整文书正文（Markdown），不要输出解释、前后缀或代码块围栏，不要编造任何数据或承诺。保留所有占位符如 [请填写联系人]。";
    }

    private String buildPolishPrompt(String type, String tone, LocalDraft draft) {
        String toneLabel = switch (tone) {
            case "WARM" -> "温和诚恳、重视长期关系";
            case "CONCISE" -> "简洁直接、重点突出";
            default -> "正式专业、严谨有礼";
        };
        return "文书类型：" + typeLabel(type) + "\n期望语气：" + toneLabel + "\n主题：" + draft.subject() + "\n\n初稿：\n" + draft.body();
    }

    private String typeLabel(String type) {
        return switch (type) {
            case "DUNNING" -> "应收账款催款函";
            case "SALES_FOLLOWUP" -> "客户跟进与复购邀请邮件";
            case "PURCHASE_REMINDER" -> "采购交期跟催函";
            default -> "销售订单内部交接摘要";
        };
    }

    private String statusLabel(String status) {
        return switch (status) {
            case "DRAFT" -> "草稿";
            case "CONFIRMED" -> "已确认";
            case "SHIPPED" -> "已发货";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    private record LocalDraft(String subject, String body, String targetLabel) {
    }

    public record DraftResult(String type, String subject, String content, String provider, String mode,
                              String targetLabel, LocalDateTime generatedAt) {
    }

    public record Option(Long id, String label, String sublabel, String tag) {
    }

    public record DraftOptions(List<Option> receivables, List<Option> customers, List<Option> purchases, List<Option> salesOrders) {
    }
}

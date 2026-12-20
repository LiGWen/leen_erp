package com.leen.erp.ai;

import com.leen.erp.common.MoneyUtils;
import com.leen.erp.dashboard.DashboardService;
import com.leen.erp.finance.FinanceService;
import com.leen.erp.inventory.InventoryService;
import com.leen.erp.inventory.StockMovement;
import com.leen.erp.inventory.StockMovementRepository;
import com.leen.erp.masterdata.Partner;
import com.leen.erp.masterdata.PartnerRepository;
import com.leen.erp.production.ProductionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 可解释的经营洞察引擎：所有结论均由当前租户的真实单据、库存与账务数据实时推导。
 */
@Service
@RequiredArgsConstructor
public class AiInsightService {
    private final DashboardService dashboardService;
    private final FinanceService financeService;
    private final InventoryService inventoryService;
    private final PartnerRepository partnerRepository;
    private final ProductionService productionService;
    private final StockMovementRepository movementRepository;

    @Transactional(readOnly = true)
    public List<AiInsight> insights() {
        DashboardService.DashboardOverview ov = dashboardService.overview();
        List<InventoryService.ProductStockView> stocks = inventoryService.goodsStockViews();
        List<AiInsight> result = new ArrayList<>();

        // 1. 逾期应收
        if (ov.overdueAr().signum() > 0) {
            List<FinanceService.ReceivableView> overdue = financeService.receivables("OVERDUE", null).stream()
                    .sorted(Comparator.comparing(FinanceService.ReceivableView::remainingAmount).reversed()).toList();
            FinanceService.ReceivableView top = overdue.get(0);
            double pct = ov.arOutstanding().signum() > 0
                    ? ov.overdueAr().divide(ov.arOutstanding(), 4, RoundingMode.HALF_UP).doubleValue() * 100 : 0;
            String severity = pct >= 40 ? "CRITICAL" : (pct >= 20 || ov.overdueAr().compareTo(new BigDecimal("100000")) > 0 ? "HIGH" : "MEDIUM");
            result.add(new AiInsight("fin-overdue", severity, "FINANCE", "财务风险", "应收账款逾期需要跟进",
                    "当前逾期应收 ¥" + ov.overdueAr() + "，占应收余额 " + fmt(pct) + "%，共 " + overdue.size() + " 张单据。金额最高的是 "
                            + top.customerName() + "（¥" + top.remainingAmount() + "，已逾期 " + top.overdueDays() + " 天）。",
                    "¥" + ov.overdueAr(), "建议优先对 " + top.customerName() + " 发起催收，并使用 AI 文书生成催款函；对逾期超过 60 天的客户暂停赊销。",
                    "/finance/receivables", "查看应收"));
        }

        // 2. 低库存 / 缺货
        List<InventoryService.ProductStockView> low = stocks.stream()
                .filter(s -> s.safetyStock().signum() > 0 && s.onHand().compareTo(s.safetyStock()) <= 0)
                .sorted(Comparator.comparing(InventoryService.ProductStockView::onHand)).toList();
        if (!low.isEmpty()) {
            long out = low.stream().filter(s -> s.onHand().signum() <= 0).count();
            String topNames = low.stream().limit(3).map(s -> s.name() + "（现有 " + plain(s.onHand()) + " / 安全 " + plain(s.safetyStock()) + "）")
                    .collect(Collectors.joining("、"));
            result.add(new AiInsight("inv-low", out > 0 ? "HIGH" : "MEDIUM", "INVENTORY", "库存运营",
                    out > 0 ? "存在缺货风险，建议立即补货" : "部分商品低于安全库存",
                    "共 " + low.size() + " 个 SKU 触发库存预警，其中 " + out + " 个已缺货。重点关注：" + topNames + "。",
                    low.size() + " 个 SKU", "打开「智能预测」查看基于近 30 天出库速度的补货建议，优先处理缺货与高周转物料。",
                    "/inventory?lowStock=1", "查看预警库存"));
        }

        // 3. 超储积压
        List<InventoryService.ProductStockView> over = stocks.stream()
                .filter(s -> s.maxStock().signum() > 0 && s.onHand().compareTo(s.maxStock()) > 0).toList();
        if (!over.isEmpty()) {
            BigDecimal excessValue = over.stream().map(s -> s.onHand().subtract(s.maxStock()).multiply(s.avgCost()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            result.add(new AiInsight("inv-over", excessValue.compareTo(new BigDecimal("100000")) > 0 ? "MEDIUM" : "LOW", "INVENTORY", "库存运营",
                    "库存超出上限，资金占用偏高",
                    over.size() + " 个 SKU 高于库存上限，超储部分占用资金约 ¥" + MoneyUtils.money(excessValue) + "。包括 "
                            + over.stream().limit(3).map(InventoryService.ProductStockView::name).collect(Collectors.joining("、")) + "。",
                    "¥" + MoneyUtils.money(excessValue), "暂停超储商品的新增采购，评估促销、调拨或与供应商协商退换货。",
                    "/inventory", "查看库存余额"));
        }

        // 4. 客户授信集中度
        Map<Long, BigDecimal> exposure = new HashMap<>();
        for (FinanceService.ReceivableView ar : financeService.receivables(null, null)) {
            if (ar.remainingAmount().signum() > 0) {
                exposure.merge(ar.customerId(), ar.remainingAmount(), BigDecimal::add);
            }
        }
        record CreditRisk(Partner partner, BigDecimal used, double ratio) {
        }
        List<CreditRisk> creditRisks = new ArrayList<>();
        for (Partner p : partnerRepository.findAll()) {
            if (!"ACTIVE".equals(p.getStatus()) || p.getCreditLimit().signum() <= 0) {
                continue;
            }
            BigDecimal used = exposure.getOrDefault(p.getId(), BigDecimal.ZERO);
            double ratio = used.divide(p.getCreditLimit(), 4, RoundingMode.HALF_UP).doubleValue();
            if (ratio >= 0.8) {
                creditRisks.add(new CreditRisk(p, used, ratio));
            }
        }
        creditRisks.sort((a, b) -> Double.compare(b.ratio, a.ratio));
        if (!creditRisks.isEmpty()) {
            CreditRisk top = creditRisks.get(0);
            result.add(new AiInsight("cust-credit", top.ratio >= 0.95 ? "HIGH" : "MEDIUM", "CUSTOMER", "客户信用",
                    "客户授信额度接近上限",
                    top.partner.getName() + " 已占用授信 ¥" + MoneyUtils.money(top.used) + " / ¥" + MoneyUtils.money(top.partner.getCreditLimit())
                            + "（" + fmt(top.ratio * 100) + "%），" + (creditRisks.size() > 1 ? "另有 " + (creditRisks.size() - 1) + " 家客户超过 80%。" : "继续赊销将触发额度校验。"),
                    fmt(top.ratio * 100) + "%", "发货前确认回款计划；如业务确需扩量，请先完成信用复审并调整授信额度。",
                    "/customers", "查看客户"));
        }

        // 5. 毛利变化
        List<DashboardService.MonthlySales> trend = ov.salesTrend();
        if (trend.size() >= 2 && ov.revenueThisMonth().signum() > 0) {
            DashboardService.MonthlySales last = trend.get(trend.size() - 1);
            DashboardService.MonthlySales prev = trend.get(trend.size() - 2);
            double prevMargin = last.revenue().signum() > 0 ? last.grossProfit().doubleValue() / last.revenue().doubleValue() * 100 : 0;
            if (ov.grossMargin() < 15 || (prevMargin > 0 && ov.grossMargin() < prevMargin - 3)) {
                result.add(new AiInsight("profit-margin", "MEDIUM", "PROFIT", "盈利能力", "毛利率承压，需要复盘价格与成本",
                        "本月毛利率 " + fmt(ov.grossMargin()) + "%，上月为 " + fmt(prevMargin) + "%。成本上升或低毛利订单占比提高都会侵蚀利润。",
                        fmt(ov.grossMargin()) + "%", "复盘低毛利订单折扣审批，关注高毛利商品组合，并核对采购入库成本。",
                        "/sales/orders", "查看销售订单"));
            }
        }

        // 6. 滞销库存
        Set<Long> soldRecently = new HashSet<>();
        for (StockMovement m : movementRepository.findByOccurredAtAfterOrderByIdAsc(LocalDateTime.now().minusDays(45))) {
            if (("SALES_OUT".equals(m.getMovementType()) || "PRODUCTION_ISSUE".equals(m.getMovementType())) && m.getQuantity().signum() < 0) {
                soldRecently.add(m.getProductId());
            }
        }
        List<InventoryService.ProductStockView> slow = stocks.stream()
                .filter(s -> s.onHand().signum() > 0 && !soldRecently.contains(s.productId())).toList();
        if (!slow.isEmpty()) {
            BigDecimal slowValue = slow.stream().map(InventoryService.ProductStockView::stockValue).reduce(BigDecimal.ZERO, BigDecimal::add);
            result.add(new AiInsight("inv-slow", slowValue.compareTo(new BigDecimal("50000")) > 0 ? "MEDIUM" : "LOW", "INVENTORY", "库存运营",
                    "存在滞销库存，周转效率有提升空间",
                    slow.size() + " 个 SKU 近 45 天没有销售出库，占用资金 ¥" + MoneyUtils.money(slowValue) + "。包括 "
                            + slow.stream().limit(3).map(InventoryService.ProductStockView::name).collect(Collectors.joining("、")) + "。",
                    "¥" + MoneyUtils.money(slowValue), "制定组合促销或客户定向推荐；若为原材料，检查是否可被其他成品 BOM 消耗。",
                    "/inventory", "查看库存余额"));
        }

        // 7. 生产待下达工单齐套检查
        List<ProductionService.WorkOrderView> draftOrders = productionService.listWorkOrders("DRAFT", null);
        List<String> shortages = new ArrayList<>();
        for (ProductionService.WorkOrderView wo : draftOrders) {
            for (ProductionService.RequirementView req : wo.requirements()) {
                BigDecimal remainingNeed = req.requiredQty().subtract(req.issuedQty());
                if (remainingNeed.signum() > 0 && req.availableQty().compareTo(remainingNeed) < 0) {
                    shortages.add(wo.sku() + " 缺少 " + req.productName() + " " + plain(remainingNeed.subtract(req.availableQty())));
                }
            }
        }
        if (!shortages.isEmpty()) {
            result.add(new AiInsight("prod-shortage", "HIGH", "PRODUCTION", "生产交付", "待下达工单存在物料缺口",
                    "草稿工单齐套检查发现 " + shortages.size() + " 项缺口：" + shortages.stream().limit(3).collect(Collectors.joining("；")) + "。",
                    shortages.size() + " 项", "先发起采购补料或调整工单数量，再执行下达，避免预占失败。",
                    "/production/work-orders", "查看生产工单"));
        }

        // 8. 销售动能
        if (ov.revenueLastMonth().signum() > 0) {
            if (ov.revenueMoM() <= -10) {
                result.add(new AiInsight("sales-momentum", "MEDIUM", "SALES", "销售增长", "本月收入环比明显回落",
                        "本月确认收入 ¥" + ov.revenueThisMonth() + "，较上月 ¥" + ov.revenueLastMonth() + " 下降 " + fmt(Math.abs(ov.revenueMoM())) + "%。",
                        fmt(ov.revenueMoM()) + "%", "检查已确认未发货订单的交付节奏，推动在谈客户尽快下单，并跟进重点客户的回款与复购。",
                        "/sales/orders", "查看销售订单"));
            } else if (ov.revenueMoM() >= 10) {
                result.add(new AiInsight("sales-momentum", "INFO", "SALES", "销售增长", "销售增长动能良好",
                        "本月确认收入 ¥" + ov.revenueThisMonth() + "，环比增长 " + fmt(ov.revenueMoM()) + "%，增长主要来自已发货订单。",
                        "+" + fmt(ov.revenueMoM()) + "%", "关注高增长商品的库存覆盖天数，提前补货避免缺货；总结成交打法复制到同类客户。",
                        "/ai/forecast", "查看未来预测"));
            }
        }
        if (result.isEmpty()) {
            result.add(new AiInsight("healthy", "INFO", "GENERAL", "经营健康", "经营指标整体健康",
                    "当前未发现逾期、缺货、超储或授信集中等风险信号，建议继续关注订单交付与现金流节奏。", "健康",
                    "可使用 AI 助手查询具体指标，或查看销售预测安排下一阶段备货。", "/ai/assistant", "问问 AI 助手"));
        }
        Map<String, Integer> rank = Map.of("CRITICAL", 0, "HIGH", 1, "MEDIUM", 2, "LOW", 3, "INFO", 4);
        result.sort(Comparator.comparingInt(i -> rank.getOrDefault(i.severity(), 9)));
        return result;
    }

    private String fmt(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).toPlainString();
    }

    private String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    public record AiInsight(String id, String severity, String type, String categoryLabel, String title, String summary,
                            String metric, String suggestion, String actionPath, String actionLabel) {
    }
}

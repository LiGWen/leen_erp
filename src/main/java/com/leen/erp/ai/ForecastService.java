package com.leen.erp.ai;

import com.leen.erp.common.MoneyUtils;
import com.leen.erp.config.AiProperties;
import com.leen.erp.dashboard.DashboardService;
import com.leen.erp.inventory.InventoryService;
import com.leen.erp.inventory.StockMovement;
import com.leen.erp.inventory.StockMovementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 轻量预测引擎：不依赖外部模型即可运行的销售趋势预测与库存补货建议。
 * 数据量变大后可将同类接口替换为 Python 时序模型服务，前端协议保持不变。
 */
@Service
@RequiredArgsConstructor
public class ForecastService {
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final List<String> TIERS = List.of("CRITICAL", "HIGH", "MEDIUM", "LOW");
    private final DashboardService dashboardService;
    private final InventoryService inventoryService;
    private final StockMovementRepository movementRepository;
    private final AiProperties aiProperties;

    @Transactional(readOnly = true)
    public SalesForecast salesForecast() {
        List<DashboardService.MonthlySales> trend = dashboardService.overview().salesTrend();
        List<HistoryPoint> history = trend.stream().map(m -> new HistoryPoint(m.month(), m.revenue())).toList();
        int n = trend.size();
        double[] y = trend.stream().mapToDouble(m -> m.revenue().doubleValue()).toArray();
        double sumX = 0, sumY = 0, sumXY = 0, sumXX = 0;
        for (int i = 0; i < n; i++) {
            sumX += i;
            sumY += y[i];
            sumXY += i * y[i];
            sumXX += (double) i * i;
        }
        double denominator = n * sumXX - sumX * sumX;
        double slope = denominator == 0 ? 0 : (n * sumXY - sumX * sumY) / denominator;
        double intercept = n == 0 ? 0 : (sumY - slope * sumX) / n;
        double ssTot = 0, ssRes = 0;
        double meanY = n == 0 ? 0 : sumY / n;
        for (int i = 0; i < n; i++) {
            double fitted = intercept + slope * i;
            ssTot += Math.pow(y[i] - meanY, 2);
            ssRes += Math.pow(y[i] - fitted, 2);
        }
        double r2 = ssTot == 0 ? 0 : Math.max(0, 1 - ssRes / ssTot);
        double residualStd = n > 2 ? Math.sqrt(ssRes / (n - 2)) : 0;
        YearMonth baseMonth = n == 0 ? YearMonth.now() : YearMonth.parse(trend.get(n - 1).month(), MONTH);
        List<ForecastPoint> forecast = new ArrayList<>();
        double previous = n == 0 ? 0 : y[n - 1];
        BigDecimal totalForecast = BigDecimal.ZERO;
        for (int step = 1; step <= 3; step++) {
            int x = n - 1 + step;
            double predicted = Math.max(0, intercept + slope * x);
            double band = Math.max(predicted * 0.08, 1.28 * residualStd);
            double lower = Math.max(0, predicted - band);
            double upper = predicted + band;
            double growth = previous > 0 ? (predicted - previous) / previous * 100 : 0;
            BigDecimal predMoney = BigDecimal.valueOf(predicted).setScale(2, RoundingMode.HALF_UP);
            totalForecast = totalForecast.add(predMoney);
            forecast.add(new ForecastPoint(baseMonth.plusMonths(step).format(MONTH), predMoney,
                    BigDecimal.valueOf(lower).setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.valueOf(upper).setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.valueOf(growth).setScale(1, RoundingMode.HALF_UP).doubleValue()));
            previous = predicted;
        }
        String explanation = "基于最近 " + n + " 个月已发货确认收入，采用最小二乘线性回归拟合趋势，预测区间按 80% 置信带估算。"
                + "该模型适合作为经营推演的基线，不替代预算与人工判断。";
        return new SalesForecast(history, forecast, "加权线性回归 · 80% 置信区间", explanation, BigDecimal.valueOf(r2).setScale(2, RoundingMode.HALF_UP).doubleValue(),
                forecast.isEmpty() ? BigDecimal.ZERO : forecast.get(0).predicted(), totalForecast.setScale(2, RoundingMode.HALF_UP));
    }

    @Transactional(readOnly = true)
    public ReplenishmentPlan replenishment() {
        int leadTime = Math.max(1, aiProperties.getLeadTimeDays());
        int coverDays = Math.max(1, aiProperties.getCoverDays());
        int lookback = 30;
        LocalDateTime from = LocalDateTime.now().minusDays(lookback);
        Map<Long, BigDecimal> outbound = new HashMap<>();
        for (StockMovement movement : movementRepository.findByOccurredAtAfterOrderByIdAsc(from)) {
            if ("SALES_OUT".equals(movement.getMovementType()) && movement.getQuantity().signum() < 0) {
                outbound.merge(movement.getProductId(), movement.getQuantity().abs(), BigDecimal::add);
            }
        }
        List<ReplenishmentItem> items = new ArrayList<>();
        for (InventoryService.ProductStockView stock : inventoryService.goodsStockViews()) {
            if (!"ACTIVE".equals(stock.status())) {
                continue;
            }
            BigDecimal demand30 = outbound.getOrDefault(stock.productId(), BigDecimal.ZERO);
            BigDecimal avgDaily = demand30.divide(BigDecimal.valueOf(lookback), 4, RoundingMode.HALF_UP);
            BigDecimal target;
            String reason;
            if (avgDaily.signum() > 0) {
                target = avgDaily.multiply(BigDecimal.valueOf(leadTime + coverDays)).add(stock.safetyStock());
                reason = "近 30 天日均出库 " + avgDaily.stripTrailingZeros().toPlainString() + "，覆盖 " + (leadTime + coverDays) + " 天用量与安全库存";
            } else {
                if (stock.onHand().compareTo(stock.safetyStock()) > 0) {
                    continue;
                }
                target = stock.safetyStock().signum() > 0 ? stock.safetyStock().multiply(BigDecimal.valueOf(2)) : BigDecimal.ZERO;
                reason = "近 30 天无销售出库且低于安全库存，建议补至 2 倍安全库存";
            }
            if (stock.maxStock().signum() > 0 && stock.onHand().compareTo(stock.maxStock()) >= 0) {
                continue;
            }
            BigDecimal suggested = target.subtract(stock.available()).setScale(0, RoundingMode.CEILING);
            if (suggested.signum() <= 0) {
                continue;
            }
            if (stock.maxStock().signum() > 0) {
                BigDecimal room = stock.maxStock().subtract(stock.onHand()).setScale(0, RoundingMode.CEILING);
                if (room.signum() > 0 && suggested.compareTo(room) > 0) {
                    suggested = room;
                    reason += "（已按库存上限收敛）";
                }
            }
            if (suggested.signum() <= 0) {
                continue;
            }
            String urgency;
            if (stock.available().signum() <= 0 || stock.onHand().compareTo(stock.safetyStock().multiply(new BigDecimal("0.5"))) <= 0) {
                urgency = "CRITICAL";
            } else if (stock.onHand().compareTo(stock.safetyStock()) <= 0) {
                urgency = "HIGH";
            } else {
                urgency = "MEDIUM";
            }
            BigDecimal unitCost = stock.avgCost().signum() > 0 ? stock.avgCost() : stock.purchasePrice();
            items.add(new ReplenishmentItem(stock.productId(), stock.sku(), stock.name(), stock.unit(), stock.onHand(), stock.available(),
                    stock.safetyStock(), avgDaily, leadTime, coverDays, MoneyUtils.qty(target), suggested,
                    MoneyUtils.money(suggested.multiply(unitCost)), urgency, reason));
        }
        items.sort(Comparator.comparingInt((ReplenishmentItem i) -> TIERS.indexOf(i.urgency()))
                .thenComparing(i -> i.available().compareTo(BigDecimal.ZERO) <= 0 ? 0 : 1)
                .thenComparing(ReplenishmentItem::sku));
        BigDecimal totalEstimated = items.stream().map(ReplenishmentItem::estimatedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        String summary = items.isEmpty() ? "当前库存水位健康，无需补货建议。" : "共 " + items.size() + " 个 SKU 建议补货，预计采购金额 ¥" + MoneyUtils.money(totalEstimated);
        return new ReplenishmentPlan(items, leadTime, coverDays, lookback, "库存流水速度 + 安全库存 + 采购提前期模型", summary, LocalDateTime.now());
    }

    public record HistoryPoint(String month, BigDecimal revenue) {
    }

    public record ForecastPoint(String month, BigDecimal predicted, BigDecimal lower, BigDecimal upper, double growthRate) {
    }

    public record SalesForecast(List<HistoryPoint> history, List<ForecastPoint> forecast, String method, String explanation,
                                double r2, BigDecimal nextMonthForecast, BigDecimal totalForecast) {
    }

    public record ReplenishmentItem(Long productId, String sku, String name, String unit, BigDecimal onHand, BigDecimal available,
                                    BigDecimal safetyStock, BigDecimal avgDailyOut, int leadTimeDays, int coverDays,
                                    BigDecimal targetStock, BigDecimal suggestedQty, BigDecimal estimatedAmount, String urgency, String reason) {
    }

    public record ReplenishmentPlan(List<ReplenishmentItem> items, int leadTimeDays, int coverDays, int lookbackDays,
                                    String method, String summary, LocalDateTime generatedAt) {
    }
}

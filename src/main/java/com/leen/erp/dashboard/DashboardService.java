package com.leen.erp.dashboard;

import com.leen.erp.finance.FinanceService;
import com.leen.erp.inventory.InventoryService;
import com.leen.erp.masterdata.PartnerRepository;
import com.leen.erp.purchase.PurchaseOrder;
import com.leen.erp.purchase.PurchaseOrderRepository;
import com.leen.erp.sales.SalesOrder;
import com.leen.erp.sales.SalesOrderLine;
import com.leen.erp.sales.SalesOrderLineRepository;
import com.leen.erp.sales.SalesOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DashboardService {
    private final SalesOrderRepository salesOrderRepository;
    private final SalesOrderLineRepository salesOrderLineRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final PartnerRepository partnerRepository;
    private final InventoryService inventoryService;
    private final FinanceService financeService;

    @Transactional(readOnly = true)
    public DashboardOverview overview() {
        LocalDate today = LocalDate.now();
        YearMonth currentMonth = YearMonth.from(today);
        YearMonth lastMonth = currentMonth.minusMonths(1);
        List<SalesOrder> orders = salesOrderRepository.findAllByOrderByIdDesc();
        List<SalesOrderLine> allLines = salesOrderLineRepository.findAll();
        Map<Long, List<SalesOrderLine>> linesByOrder = new HashMap<>();
        for (SalesOrderLine line : allLines) {
            linesByOrder.computeIfAbsent(line.getOrderId(), k -> new ArrayList<>()).add(line);
        }
        Map<Long, String> partnerNames = new HashMap<>();
        partnerRepository.findAll().forEach(p -> partnerNames.put(p.getId(), p.getName()));

        BigDecimal revenueThisMonth = BigDecimal.ZERO;
        BigDecimal revenueLastMonth = BigDecimal.ZERO;
        BigDecimal costThisMonth = BigDecimal.ZERO;
        BigDecimal costLastMonth = BigDecimal.ZERO;
        int shippedThisMonth = 0;
        Map<YearMonth, BigDecimal[]> trend = new LinkedHashMap<>();
        for (int i = 5; i >= 0; i--) {
            trend.put(currentMonth.minusMonths(i), new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
        }
        Map<Long, BigDecimal[]> customerRevenue = new LinkedHashMap<>();
        Map<Long, Integer> customerOrders = new HashMap<>();
        Map<Long, BigDecimal[]> productRevenue = new LinkedHashMap<>();
        Map<Long, String[]> productMeta = new HashMap<>();
        Map<Long, BigDecimal> shippedTotalByCustomer = new HashMap<>();
        BigDecimal totalShippedNet = BigDecimal.ZERO;

        for (SalesOrder order : orders) {
            if (!"SHIPPED".equals(order.getStatus()) || order.getShippedDate() == null) {
                continue;
            }
            YearMonth ym = YearMonth.from(order.getShippedDate());
            if (ym.equals(currentMonth)) {
                revenueThisMonth = revenueThisMonth.add(order.getNetAmount());
                costThisMonth = costThisMonth.add(order.getCostAmount());
                shippedThisMonth++;
            } else if (ym.equals(lastMonth)) {
                revenueLastMonth = revenueLastMonth.add(order.getNetAmount());
                costLastMonth = costLastMonth.add(order.getCostAmount());
            }
            if (trend.containsKey(ym)) {
                BigDecimal[] values = trend.get(ym);
                values[0] = values[0].add(order.getNetAmount());
                values[1] = values[1].add(order.getCostAmount());
                values[2] = values[2].add(BigDecimal.ONE);
            }
            totalShippedNet = totalShippedNet.add(order.getNetAmount());
            customerRevenue.computeIfAbsent(order.getCustomerId(), k -> new BigDecimal[]{BigDecimal.ZERO})[0] =
                    customerRevenue.get(order.getCustomerId())[0].add(order.getTotalAmount());
            customerOrders.merge(order.getCustomerId(), 1, Integer::sum);
            shippedTotalByCustomer.merge(order.getCustomerId(), order.getTotalAmount(), BigDecimal::add);
            for (SalesOrderLine line : linesByOrder.getOrDefault(order.getId(), List.of())) {
                BigDecimal[] agg = productRevenue.computeIfAbsent(line.getProductId(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
                agg[0] = agg[0].add(line.getNetAmount());
                agg[1] = agg[1].add(line.getQuantity());
                productMeta.putIfAbsent(line.getProductId(), new String[]{line.getSku(), line.getProductName()});
            }
        }
        BigDecimal grossProfitThisMonth = revenueThisMonth.subtract(costThisMonth);
        BigDecimal grossProfitLastMonth = revenueLastMonth.subtract(costLastMonth);
        double revenueMoM = percentChange(revenueThisMonth, revenueLastMonth);
        double grossProfitMoM = percentChange(grossProfitThisMonth, grossProfitLastMonth);
        double grossMargin = revenueThisMonth.signum() > 0
                ? grossProfitThisMonth.divide(revenueThisMonth, 4, RoundingMode.HALF_UP).doubleValue() * 100 : 0;

        DateTimeFormatter monthFmt = DateTimeFormatter.ofPattern("yyyy-MM");
        List<MonthlySales> salesTrend = trend.entrySet().stream()
                .map(e -> new MonthlySales(e.getKey().format(monthFmt), e.getValue()[0].setScale(2, RoundingMode.HALF_UP),
                        e.getValue()[1].setScale(2, RoundingMode.HALF_UP), e.getValue()[0].subtract(e.getValue()[1]).setScale(2, RoundingMode.HALF_UP),
                        e.getValue()[2].intValue()))
                .toList();

        BigDecimal totalCustomerRevenue = customerRevenue.values().stream().map(v -> v[0]).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<TopCustomer> topCustomers = customerRevenue.entrySet().stream()
                .sorted((a, b) -> b.getValue()[0].compareTo(a.getValue()[0]))
                .limit(5)
                .map(e -> new TopCustomer(e.getKey(), partnerNames.getOrDefault(e.getKey(), "未知客户"),
                        e.getValue()[0].setScale(2, RoundingMode.HALF_UP), customerOrders.getOrDefault(e.getKey(), 0),
                        share(e.getValue()[0], totalCustomerRevenue)))
                .toList();
        BigDecimal totalProductRevenue = productRevenue.values().stream().map(v -> v[0]).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<TopProduct> topProducts = productRevenue.entrySet().stream()
                .sorted((a, b) -> b.getValue()[0].compareTo(a.getValue()[0]))
                .limit(5)
                .map(e -> {
                    String[] meta = productMeta.getOrDefault(e.getKey(), new String[]{"", ""});
                    return new TopProduct(e.getKey(), meta[0], meta[1], e.getValue()[0].setScale(2, RoundingMode.HALF_UP),
                            e.getValue()[1], share(e.getValue()[0], totalProductRevenue));
                })
                .toList();

        Map<String, long[]> funnelCount = new LinkedHashMap<>();
        Map<String, BigDecimal> funnelAmount = new LinkedHashMap<>();
        for (String s : List.of("DRAFT", "CONFIRMED", "SHIPPED", "CANCELLED")) {
            funnelCount.put(s, new long[]{0});
            funnelAmount.put(s, BigDecimal.ZERO);
        }
        for (SalesOrder order : orders) {
            long[] c = funnelCount.computeIfAbsent(order.getStatus(), k -> new long[]{0});
            c[0]++;
            funnelAmount.merge(order.getStatus(), order.getTotalAmount(), BigDecimal::add);
        }
        List<StatusCount> orderFunnel = funnelCount.entrySet().stream()
                .map(e -> new StatusCount(e.getKey(), e.getValue()[0], funnelAmount.getOrDefault(e.getKey(), BigDecimal.ZERO)))
                .toList();

        int pendingShipments = (int) orders.stream().filter(o -> "CONFIRMED".equals(o.getStatus())).count();
        long draftSales = orders.stream().filter(o -> "DRAFT".equals(o.getStatus())).count();
        List<PurchaseOrder> purchaseOrders = purchaseOrderRepository.findAllByOrderByIdDesc();
        int pendingReceipts = (int) purchaseOrders.stream().filter(p -> "CONFIRMED".equals(p.getStatus())).count();
        int ordersThisMonth = (int) orders.stream().filter(o -> !"CANCELLED".equals(o.getStatus())
                && YearMonth.from(o.getOrderDate()).equals(currentMonth)).count();

        InventoryService.InventorySummary inventory = inventoryService.summary();
        FinanceService.FinanceOverview finance = financeService.overview();

        return new DashboardOverview(today, revenueThisMonth.setScale(2, RoundingMode.HALF_UP), revenueLastMonth.setScale(2, RoundingMode.HALF_UP),
                round2(revenueMoM), grossProfitThisMonth.setScale(2, RoundingMode.HALF_UP), round2(grossMargin), round2(grossProfitMoM),
                ordersThisMonth, pendingShipments, pendingReceipts, (int) draftSales, shippedThisMonth,
                inventory.totalValue(), inventory.lowStockCount(), inventory.skuCount(), finance.arOutstanding(), finance.overdueAr(),
                finance.apOutstanding(), finance.overdueAp(), finance.bankBalance(), finance.receivedThisMonth(), finance.paidThisMonth(),
                salesTrend, topCustomers, topProducts, orderFunnel, finance.aging(), finance.cashflow());
    }

    private double percentChange(BigDecimal current, BigDecimal previous) {
        if (previous == null || previous.signum() == 0) {
            return current != null && current.signum() > 0 ? 100.0 : 0.0;
        }
        return current.subtract(previous).divide(previous.abs(), 6, RoundingMode.HALF_UP).doubleValue() * 100;
    }

    private double share(BigDecimal value, BigDecimal total) {
        if (total == null || total.signum() == 0) {
            return 0;
        }
        return value.divide(total, 6, RoundingMode.HALF_UP).doubleValue() * 100;
    }

    private double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    public record MonthlySales(String month, BigDecimal revenue, BigDecimal cost, BigDecimal grossProfit, int orders) {
    }

    public record TopCustomer(Long customerId, String name, BigDecimal revenue, int orders, double share) {
    }

    public record TopProduct(Long productId, String sku, String name, BigDecimal revenue, BigDecimal quantity, double share) {
    }

    public record StatusCount(String status, long count, BigDecimal amount) {
    }

    public record DashboardOverview(LocalDate date, BigDecimal revenueThisMonth, BigDecimal revenueLastMonth, double revenueMoM,
                                    BigDecimal grossProfitThisMonth, double grossMargin, double grossProfitMoM, int ordersThisMonth,
                                    int pendingShipments, int pendingReceipts, int draftSales, int shippedThisMonth,
                                    BigDecimal inventoryValue, int lowStockCount, int skuCount, BigDecimal arOutstanding,
                                    BigDecimal overdueAr, BigDecimal apOutstanding, BigDecimal overdueAp, BigDecimal bankBalance,
                                    BigDecimal receivedThisMonth, BigDecimal paidThisMonth, List<MonthlySales> salesTrend,
                                    List<TopCustomer> topCustomers, List<TopProduct> topProducts, List<StatusCount> orderFunnel,
                                    List<FinanceService.AgingBucket> arAging, List<FinanceService.CashflowPoint> cashflow) {
    }
}

package com.leen.erp.sales;

import com.leen.erp.common.BizException;
import com.leen.erp.common.MoneyUtils;
import com.leen.erp.finance.Account;
import com.leen.erp.finance.FinanceService;
import com.leen.erp.finance.LedgerService;
import com.leen.erp.inventory.InventoryService;
import com.leen.erp.masterdata.Partner;
import com.leen.erp.masterdata.PartnerRepository;
import com.leen.erp.masterdata.PartnerService;
import com.leen.erp.masterdata.Product;
import com.leen.erp.masterdata.ProductRepository;
import com.leen.erp.masterdata.Warehouse;
import com.leen.erp.masterdata.WarehouseRepository;
import com.leen.erp.masterdata.WarehouseService;
import com.leen.erp.platform.audit.AuditService;
import com.leen.erp.platform.sequence.SequenceService;
import com.leen.erp.security.SecurityUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SalesOrderService {
    private final SalesOrderRepository orderRepository;
    private final SalesOrderLineRepository lineRepository;
    private final PartnerRepository partnerRepository;
    private final ProductRepository productRepository;
    private final WarehouseRepository warehouseRepository;
    private final WarehouseService warehouseService;
    private final InventoryService inventoryService;
    private final FinanceService financeService;
    private final LedgerService ledgerService;
    private final SequenceService sequenceService;
    private final AuditService auditService;

    @Transactional
    public SalesOrderView create(SalesOrderRequest request) {
        SalesOrder order = new SalesOrder();
        order.setOrderNo(sequenceService.next("SO"));
        order.setStatus("DRAFT");
        PricedLines priced = validateAndPrice(request, order);
        applyHeader(order, request, priced);
        order.setSalesperson(StringUtils.hasText(request.salesperson()) ? request.salesperson() : SecurityUtils.currentUsername());
        orderRepository.save(order);
        for (SalesOrderLine line : priced.lines()) {
            line.setOrderId(order.getId());
        }
        lineRepository.saveAll(priced.lines());
        auditService.log("销售管理", "CREATE_ORDER", "SALES_ORDER", order.getId(),
                "创建销售订单 " + order.getOrderNo() + "，含税金额 ¥" + order.getTotalAmount());
        return toView(order);
    }

    @Transactional
    public SalesOrderView update(Long id, SalesOrderRequest request) {
        SalesOrder order = getOrder(id);
        if (!"DRAFT".equals(order.getStatus())) {
            throw BizException.conflict("只有草稿状态的订单可以编辑");
        }
        PricedLines priced = validateAndPrice(request, order);
        applyHeader(order, request, priced);
        orderRepository.save(order);
        lineRepository.deleteByOrderId(id);
        lineRepository.flush();
        for (SalesOrderLine line : priced.lines()) {
            line.setOrderId(order.getId());
        }
        lineRepository.saveAll(priced.lines());
        auditService.log("销售管理", "UPDATE_ORDER", "SALES_ORDER", id, "更新销售订单 " + order.getOrderNo());
        return toView(order);
    }

    @Transactional
    public SalesOrderView confirm(Long id) {
        SalesOrder order = getOrder(id);
        if (!"DRAFT".equals(order.getStatus())) {
            throw BizException.conflict("只有草稿状态的订单可以确认");
        }
        Partner customer = partnerRepository.findById(order.getCustomerId()).orElseThrow(() -> BizException.notFound("客户不存在"));
        List<SalesOrderLine> lines = lineRepository.findByOrderIdOrderByIdAsc(id);
        if (customer.getCreditLimit().signum() > 0) {
            BigDecimal exposure = financeService.receivablesByCustomer(customer.getId()).stream()
                    .map(FinanceService.ReceivableView::remainingAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal after = exposure.add(order.getTotalAmount());
            if (after.compareTo(customer.getCreditLimit()) > 0) {
                throw new BizException("客户「" + customer.getName() + "」授信额度不足：额度 ¥" + MoneyUtils.money(customer.getCreditLimit())
                        + "，已用 ¥" + MoneyUtils.money(exposure) + "，本单 ¥" + order.getTotalAmount());
            }
        }
        for (SalesOrderLine line : lines) {
            if ("GOODS".equals(line.getProductType())) {
                inventoryService.reserve(line.getProductId(), order.getWarehouseId(), line.getQuantity(), "SALES_ORDER", order.getId(), order.getOrderNo());
            }
        }
        order.setStatus("CONFIRMED");
        order.setConfirmedAt(LocalDateTime.now());
        orderRepository.save(order);
        auditService.log("销售管理", "CONFIRM_ORDER", "SALES_ORDER", id, "确认销售订单 " + order.getOrderNo() + "，已预占库存");
        return toView(order);
    }

    @Transactional
    public SalesOrderView ship(Long id) {
        return shipAt(id, LocalDate.now());
    }

    /**
     * 指定发货日期，供演示数据初始化与历史单据补录使用。
     */
    @Transactional
    public SalesOrderView shipAt(Long id, LocalDate shipDate) {
        SalesOrder order = getOrder(id);
        if (!"CONFIRMED".equals(order.getStatus())) {
            throw BizException.conflict("只有已确认的订单可以发货");
        }
        LocalDate date = shipDate == null ? LocalDate.now() : shipDate;
        if (date.isBefore(order.getOrderDate())) {
            throw new BizException("发货日期不能早于下单日期");
        }
        Partner customer = partnerRepository.findById(order.getCustomerId()).orElseThrow(() -> BizException.notFound("客户不存在"));
        List<SalesOrderLine> lines = lineRepository.findByOrderIdOrderByIdAsc(id);
        BigDecimal totalCost = BigDecimal.ZERO;
        for (SalesOrderLine line : lines) {
            if ("GOODS".equals(line.getProductType())) {
                BigDecimal cost = inventoryService.shipReserved(line.getProductId(), order.getWarehouseId(), line.getQuantity(),
                        "SALES_OUT", "SALES_ORDER", order.getId(), order.getOrderNo(), "销售发货 " + order.getOrderNo());
                totalCost = totalCost.add(cost.multiply(line.getQuantity()));
            }
            line.setShippedQuantity(line.getQuantity());
        }
        lineRepository.saveAll(lines);
        order.setCostAmount(MoneyUtils.money(totalCost));
        order.setGrossProfit(MoneyUtils.money(order.getNetAmount().subtract(order.getCostAmount())));
        order.setStatus("SHIPPED");
        order.setShippedDate(date);
        orderRepository.save(order);

        int settlementDays = order.getSettlementDays() > 0 ? order.getSettlementDays() : 30;
        financeService.createReceivable(customer.getId(), customer.getName(), order.getTotalAmount(), date,
                date.plusDays(settlementDays), "SALES_ORDER", order.getId(), order.getOrderNo(), "销售订单发货生成应收");
        List<LedgerService.Line> ledgerLines = new ArrayList<>();
        ledgerLines.add(ledgerService.debit(Account.AR, order.getTotalAmount(), "应收货款 " + customer.getName()));
        ledgerLines.add(ledgerService.credit(Account.REVENUE, order.getNetAmount(), "主营业务收入 " + order.getOrderNo()));
        ledgerLines.add(ledgerService.credit(Account.TAX, order.getTaxAmount(), "销项税额 " + order.getOrderNo()));
        ledgerService.post(date, "SALES_ORDER", order.getId(), order.getOrderNo(), "销售发货确认收入：" + customer.getName(),
                ledgerLines);
        if (order.getCostAmount().signum() > 0) {
            ledgerService.post(date, "SALES_ORDER", order.getId(), order.getOrderNo(), "销售发货结转成本：" + order.getOrderNo(),
                    List.of(ledgerService.debit(Account.COGS, order.getCostAmount(), "主营业务成本"),
                            ledgerService.credit(Account.INVENTORY, order.getCostAmount(), "库存商品出库")));
        }
        auditService.log("销售管理", "SHIP_ORDER", "SALES_ORDER", id,
                "销售订单 " + order.getOrderNo() + " 发货，确认收入 ¥" + order.getNetAmount() + "，成本 ¥" + order.getCostAmount() + "，生成应收与凭证");
        return toView(order);
    }

    @Transactional
    public SalesOrderView cancel(Long id) {
        SalesOrder order = getOrder(id);
        if ("SHIPPED".equals(order.getStatus()) || "CANCELLED".equals(order.getStatus())) {
            throw BizException.conflict("已发货或已取消的订单不能取消");
        }
        if ("CONFIRMED".equals(order.getStatus())) {
            for (SalesOrderLine line : lineRepository.findByOrderIdOrderByIdAsc(id)) {
                if ("GOODS".equals(line.getProductType())) {
                    inventoryService.release(line.getProductId(), order.getWarehouseId(), line.getQuantity());
                }
            }
        }
        order.setStatus("CANCELLED");
        order.setCancelledAt(LocalDateTime.now());
        orderRepository.save(order);
        auditService.log("销售管理", "CANCEL_ORDER", "SALES_ORDER", id, "取消销售订单 " + order.getOrderNo() + "，释放预占库存");
        return toView(order);
    }

    @Transactional(readOnly = true)
    public List<SalesOrderView> list(String status, String keyword, Long customerId) {
        Map<Long, Partner> partners = new HashMap<>();
        partnerRepository.findAll().forEach(p -> partners.put(p.getId(), p));
        Map<Long, Warehouse> warehouses = new HashMap<>();
        warehouseRepository.findAll().forEach(w -> warehouses.put(w.getId(), w));
        Map<Long, List<SalesOrderLine>> lines = new HashMap<>();
        for (SalesOrderLine line : lineRepository.findAll()) {
            lines.computeIfAbsent(line.getOrderId(), k -> new ArrayList<>()).add(line);
        }
        return orderRepository.findAllByOrderByIdDesc().stream()
                .filter(o -> !StringUtils.hasText(status) || o.getStatus().equals(status))
                .filter(o -> customerId == null || customerId.equals(o.getCustomerId()))
                .filter(o -> {
                    if (!StringUtils.hasText(keyword)) {
                        return true;
                    }
                    Partner p = partners.get(o.getCustomerId());
                    return matches(o.getOrderNo(), keyword) || matches(o.getSalesperson(), keyword)
                            || (p != null && (matches(p.getName(), keyword) || matches(p.getCode(), keyword)));
                })
                .map(o -> toView(o, partners.get(o.getCustomerId()), warehouses.get(o.getWarehouseId()), lines.getOrDefault(o.getId(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public SalesOrderView get(Long id) {
        SalesOrder order = getOrder(id);
        return toView(order);
    }

    @Transactional(readOnly = true)
    public SalesOrder getOrder(Long id) {
        return orderRepository.findById(id).orElseThrow(() -> BizException.notFound("销售订单不存在"));
    }

    private PricedLines validateAndPrice(SalesOrderRequest request, SalesOrder order) {
        Partner customer = partnerRepository.findById(request.customerId()).orElseThrow(() -> BizException.notFound("客户不存在"));
        if (!"CUSTOMER".equals(customer.getType()) && !"BOTH".equals(customer.getType())) {
            throw new BizException("所选往来单位不是客户");
        }
        if (!"ACTIVE".equals(customer.getStatus())) {
            throw new BizException("客户已停用，无法下单");
        }
        Warehouse warehouse = request.warehouseId() == null ? warehouseService.getDefault()
                : warehouseRepository.findById(request.warehouseId()).orElseThrow(() -> BizException.notFound("仓库不存在"));
        if (!"ACTIVE".equals(warehouse.getStatus())) {
            throw new BizException("仓库已停用");
        }
        LocalDate orderDate = request.orderDate() == null ? LocalDate.now() : request.orderDate();
        if (request.deliveryDate() != null && request.deliveryDate().isBefore(orderDate)) {
            throw new BizException("交货日期不能早于下单日期");
        }
        order.setCustomerId(customer.getId());
        order.setOrderDate(orderDate);
        order.setDeliveryDate(request.deliveryDate());
        order.setWarehouseId(warehouse.getId());
        order.setSettlementDays(customer.getSettlementDays());
        order.setRemark(request.remark());

        List<SalesOrderLine> lines = new ArrayList<>();
        BigDecimal totalQty = BigDecimal.ZERO;
        BigDecimal netTotal = BigDecimal.ZERO;
        BigDecimal taxTotal = BigDecimal.ZERO;
        BigDecimal grossTotal = BigDecimal.ZERO;
        for (LineRequest lr : request.lines()) {
            Product product = productRepository.findById(lr.productId()).orElseThrow(() -> BizException.notFound("商品不存在，ID=" + lr.productId()));
            if (!"ACTIVE".equals(product.getStatus())) {
                throw new BizException("商品「" + product.getName() + "」已停用");
            }
            BigDecimal qty = MoneyUtils.qty(lr.quantity());
            if (qty.signum() <= 0) {
                throw new BizException("商品「" + product.getName() + "」数量必须大于 0");
            }
            BigDecimal unitPrice = MoneyUtils.money(lr.unitPrice());
            if (unitPrice.signum() < 0) {
                throw new BizException("商品「" + product.getName() + "」单价不能为负数");
            }
            BigDecimal taxRate = lr.taxRate() == null ? product.getTaxRate() : lr.taxRate();
            if (taxRate.signum() < 0 || taxRate.compareTo(new BigDecimal("0.5")) > 0) {
                throw new BizException("商品「" + product.getName() + "」税率不合法");
            }
            BigDecimal amount = MoneyUtils.money(unitPrice.multiply(qty));
            BigDecimal net = amount.divide(BigDecimal.ONE.add(taxRate), 2, RoundingMode.HALF_UP);
            BigDecimal tax = MoneyUtils.money(amount.subtract(net));
            SalesOrderLine line = new SalesOrderLine();
            line.setProductId(product.getId());
            line.setSku(product.getSku());
            line.setProductName(product.getName());
            line.setUnit(product.getUnit());
            line.setProductType(product.getProductType());
            line.setQuantity(qty);
            line.setUnitPrice(unitPrice);
            line.setTaxRate(taxRate);
            line.setAmount(amount);
            line.setNetAmount(net);
            line.setTaxAmount(tax);
            line.setShippedQuantity(BigDecimal.ZERO);
            lines.add(line);
            totalQty = totalQty.add(qty);
            netTotal = netTotal.add(net);
            taxTotal = taxTotal.add(tax);
            grossTotal = grossTotal.add(amount);
        }
        if (grossTotal.signum() <= 0) {
            throw new BizException("订单含税金额必须大于 0");
        }
        return new PricedLines(lines, MoneyUtils.qty(totalQty), MoneyUtils.money(netTotal), MoneyUtils.money(taxTotal), MoneyUtils.money(grossTotal));
    }

    private void applyHeader(SalesOrder order, SalesOrderRequest request, PricedLines priced) {
        order.setTotalQuantity(priced.totalQty());
        order.setNetAmount(priced.netAmount());
        order.setTaxAmount(priced.taxAmount());
        order.setTotalAmount(priced.totalAmount());
    }

    private SalesOrderView toView(SalesOrder o) {
        Partner p = partnerRepository.findById(o.getCustomerId()).orElse(null);
        Warehouse w = warehouseRepository.findById(o.getWarehouseId()).orElse(null);
        return toView(o, p, w, lineRepository.findByOrderIdOrderByIdAsc(o.getId()));
    }

    private SalesOrderView toView(SalesOrder o, Partner p, Warehouse w, List<SalesOrderLine> lines) {
        List<LineView> lineViews = lines.stream().map(l -> new LineView(l.getId(), l.getProductId(), l.getSku(), l.getProductName(),
                l.getUnit(), l.getProductType(), l.getQuantity(), l.getUnitPrice(), l.getTaxRate(), l.getNetAmount(),
                l.getTaxAmount(), l.getAmount(), l.getShippedQuantity())).toList();
        return new SalesOrderView(o.getId(), o.getOrderNo(), o.getCustomerId(), p == null ? "" : p.getCode(),
                p == null ? "" : p.getName(), o.getOrderDate(), o.getDeliveryDate(), o.getStatus(), o.getWarehouseId(),
                w == null ? "" : w.getName(), o.getTotalQuantity(), o.getNetAmount(), o.getTaxAmount(), o.getTotalAmount(),
                o.getCostAmount(), o.getGrossProfit(), o.getSalesperson(), o.getRemark(), o.getConfirmedAt(), o.getShippedDate(),
                o.getCancelledAt(), o.getCreatedAt(), lineViews);
    }

    private boolean matches(String source, String keyword) {
        return source != null && source.toLowerCase().contains(keyword.toLowerCase());
    }

    public record LineRequest(@NotNull(message = "请选择商品") Long productId,
                              @NotNull(message = "请填写数量") @DecimalMin(value = "0.0001", message = "数量必须大于 0") BigDecimal quantity,
                              @NotNull(message = "请填写单价") @DecimalMin(value = "0", message = "单价不能为负数") BigDecimal unitPrice,
                              @DecimalMin(value = "0", message = "税率不能为负数") @DecimalMax(value = "0.5", message = "税率不合理") BigDecimal taxRate) {
    }

    public record SalesOrderRequest(@NotNull(message = "请选择客户") Long customerId,
                                    LocalDate orderDate, LocalDate deliveryDate, Long warehouseId,
                                    String salesperson, String remark,
                                    @NotEmpty(message = "请至少添加一行商品明细") @Valid List<LineRequest> lines) {
    }

    private record PricedLines(List<SalesOrderLine> lines, BigDecimal totalQty, BigDecimal netAmount, BigDecimal taxAmount, BigDecimal totalAmount) {
    }

    public record LineView(Long id, Long productId, String sku, String productName, String unit, String productType,
                           BigDecimal quantity, BigDecimal unitPrice, BigDecimal taxRate, BigDecimal netAmount,
                           BigDecimal taxAmount, BigDecimal amount, BigDecimal shippedQuantity) {
    }

    public record SalesOrderView(Long id, String orderNo, Long customerId, String customerCode, String customerName,
                                 LocalDate orderDate, LocalDate deliveryDate, String status, Long warehouseId,
                                 String warehouseName, BigDecimal totalQuantity, BigDecimal netAmount, BigDecimal taxAmount,
                                 BigDecimal totalAmount, BigDecimal costAmount, BigDecimal grossProfit, String salesperson,
                                 String remark, LocalDateTime confirmedAt, LocalDate shippedDate, LocalDateTime cancelledAt,
                                 LocalDateTime createdAt, List<LineView> lines) {
    }
}

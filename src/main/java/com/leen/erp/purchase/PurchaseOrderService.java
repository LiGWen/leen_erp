package com.leen.erp.purchase;

import com.leen.erp.common.BizException;
import com.leen.erp.common.MoneyUtils;
import com.leen.erp.finance.Account;
import com.leen.erp.finance.FinanceService;
import com.leen.erp.finance.LedgerService;
import com.leen.erp.inventory.InventoryService;
import com.leen.erp.masterdata.Partner;
import com.leen.erp.masterdata.PartnerRepository;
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
public class PurchaseOrderService {
    private final PurchaseOrderRepository orderRepository;
    private final PurchaseOrderLineRepository lineRepository;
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
    public PurchaseOrderView create(PurchaseOrderRequest request) {
        PurchaseOrder order = new PurchaseOrder();
        order.setOrderNo(sequenceService.next("PO"));
        order.setStatus("DRAFT");
        PricedLines priced = validateAndPrice(request, order);
        applyHeader(order, priced);
        order.setBuyer(StringUtils.hasText(request.buyer()) ? request.buyer() : SecurityUtils.currentUsername());
        orderRepository.save(order);
        for (PurchaseOrderLine line : priced.lines()) {
            line.setOrderId(order.getId());
        }
        lineRepository.saveAll(priced.lines());
        auditService.log("采购管理", "CREATE_ORDER", "PURCHASE_ORDER", order.getId(),
                "创建采购订单 " + order.getOrderNo() + "，含税金额 ¥" + order.getTotalAmount());
        return toView(order);
    }

    @Transactional
    public PurchaseOrderView update(Long id, PurchaseOrderRequest request) {
        PurchaseOrder order = getOrder(id);
        if (!"DRAFT".equals(order.getStatus())) {
            throw BizException.conflict("只有草稿状态的采购单可以编辑");
        }
        PricedLines priced = validateAndPrice(request, order);
        applyHeader(order, priced);
        orderRepository.save(order);
        lineRepository.deleteByOrderId(id);
        lineRepository.flush();
        for (PurchaseOrderLine line : priced.lines()) {
            line.setOrderId(order.getId());
        }
        lineRepository.saveAll(priced.lines());
        auditService.log("采购管理", "UPDATE_ORDER", "PURCHASE_ORDER", id, "更新采购订单 " + order.getOrderNo());
        return toView(order);
    }

    @Transactional
    public PurchaseOrderView confirm(Long id) {
        PurchaseOrder order = getOrder(id);
        if (!"DRAFT".equals(order.getStatus())) {
            throw BizException.conflict("只有草稿状态的采购单可以确认");
        }
        order.setStatus("CONFIRMED");
        order.setConfirmedAt(LocalDateTime.now());
        orderRepository.save(order);
        auditService.log("采购管理", "CONFIRM_ORDER", "PURCHASE_ORDER", id, "确认采购订单 " + order.getOrderNo());
        return toView(order);
    }

    @Transactional
    public PurchaseOrderView receive(Long id) {
        return receiveAt(id, LocalDate.now());
    }

    /**
     * 指定收货日期，供演示数据初始化与历史单据补录使用。
     */
    @Transactional
    public PurchaseOrderView receiveAt(Long id, LocalDate receiveDate) {
        PurchaseOrder order = getOrder(id);
        if (!"CONFIRMED".equals(order.getStatus())) {
            throw BizException.conflict("只有已确认的采购单可以收货入库");
        }
        LocalDate date = receiveDate == null ? LocalDate.now() : receiveDate;
        if (date.isBefore(order.getOrderDate())) {
            throw new BizException("收货日期不能早于采购日期");
        }
        Partner supplier = partnerRepository.findById(order.getSupplierId()).orElseThrow(() -> BizException.notFound("供应商不存在"));
        List<PurchaseOrderLine> lines = lineRepository.findByOrderIdOrderByIdAsc(order.getId());
        for (PurchaseOrderLine line : lines) {
            BigDecimal unitCost = line.getNetAmount().divide(line.getQuantity(), 4, RoundingMode.HALF_UP);
            inventoryService.increase(line.getProductId(), order.getWarehouseId(), line.getQuantity(), unitCost,
                    "PURCHASE_IN", "PURCHASE_ORDER", order.getId(), order.getOrderNo(), "采购入库 " + order.getOrderNo());
            line.setReceivedQuantity(line.getQuantity());
        }
        lineRepository.saveAll(lines);
        order.setStatus("RECEIVED");
        order.setReceivedDate(date);
        orderRepository.save(order);

        int settlementDays = order.getSettlementDays() > 0 ? order.getSettlementDays() : 30;
        financeService.createPayable(supplier.getId(), supplier.getName(), order.getTotalAmount(), date, date.plusDays(settlementDays),
                "PURCHASE_ORDER", order.getId(), order.getOrderNo(), "采购收货生成应付");
        ledgerService.post(date, "PURCHASE_ORDER", order.getId(), order.getOrderNo(), "采购入库：" + supplier.getName(),
                List.of(ledgerService.debit(Account.INVENTORY, order.getNetAmount(), "原材料/库存商品入库 " + order.getOrderNo()),
                        ledgerService.debit(Account.TAX, order.getTaxAmount(), "进项税额 " + order.getOrderNo()),
                        ledgerService.credit(Account.AP, order.getTotalAmount(), "应付货款 " + supplier.getName())));
        auditService.log("采购管理", "RECEIVE_ORDER", "PURCHASE_ORDER", id,
                "采购订单 " + order.getOrderNo() + " 收货入库，存货成本 ¥" + order.getNetAmount() + "，生成应付与凭证");
        return toView(order);
    }

    @Transactional
    public PurchaseOrderView cancel(Long id) {
        PurchaseOrder order = getOrder(id);
        if ("RECEIVED".equals(order.getStatus()) || "CANCELLED".equals(order.getStatus())) {
            throw BizException.conflict("已入库或已取消的采购单不能取消");
        }
        order.setStatus("CANCELLED");
        order.setCancelledAt(LocalDateTime.now());
        orderRepository.save(order);
        auditService.log("采购管理", "CANCEL_ORDER", "PURCHASE_ORDER", id, "取消采购订单 " + order.getOrderNo());
        return toView(order);
    }

    @Transactional(readOnly = true)
    public List<PurchaseOrderView> list(String status, String keyword, Long supplierId) {
        Map<Long, Partner> partners = new HashMap<>();
        partnerRepository.findAll().forEach(p -> partners.put(p.getId(), p));
        Map<Long, Warehouse> warehouses = new HashMap<>();
        warehouseRepository.findAll().forEach(w -> warehouses.put(w.getId(), w));
        Map<Long, List<PurchaseOrderLine>> lines = new HashMap<>();
        for (PurchaseOrderLine line : lineRepository.findAll()) {
            lines.computeIfAbsent(line.getOrderId(), k -> new ArrayList<>()).add(line);
        }
        return orderRepository.findAllByOrderByIdDesc().stream()
                .filter(o -> !StringUtils.hasText(status) || o.getStatus().equals(status))
                .filter(o -> supplierId == null || supplierId.equals(o.getSupplierId()))
                .filter(o -> {
                    if (!StringUtils.hasText(keyword)) {
                        return true;
                    }
                    Partner p = partners.get(o.getSupplierId());
                    return matches(o.getOrderNo(), keyword) || matches(o.getBuyer(), keyword)
                            || (p != null && (matches(p.getName(), keyword) || matches(p.getCode(), keyword)));
                })
                .map(o -> toView(o, partners.get(o.getSupplierId()), warehouses.get(o.getWarehouseId()), lines.getOrDefault(o.getId(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public PurchaseOrderView get(Long id) {
        return toView(getOrder(id));
    }

    public PurchaseOrder getOrder(Long id) {
        return orderRepository.findById(id).orElseThrow(() -> BizException.notFound("采购订单不存在"));
    }

    private PricedLines validateAndPrice(PurchaseOrderRequest request, PurchaseOrder order) {
        Partner supplier = partnerRepository.findById(request.supplierId()).orElseThrow(() -> BizException.notFound("供应商不存在"));
        if (!"SUPPLIER".equals(supplier.getType()) && !"BOTH".equals(supplier.getType())) {
            throw new BizException("所选往来单位不是供应商");
        }
        if (!"ACTIVE".equals(supplier.getStatus())) {
            throw new BizException("供应商已停用，无法采购");
        }
        Warehouse warehouse = request.warehouseId() == null ? warehouseService.getDefault()
                : warehouseRepository.findById(request.warehouseId()).orElseThrow(() -> BizException.notFound("仓库不存在"));
        if (!"ACTIVE".equals(warehouse.getStatus())) {
            throw new BizException("仓库已停用");
        }
        LocalDate orderDate = request.orderDate() == null ? LocalDate.now() : request.orderDate();
        if (request.expectedDate() != null && request.expectedDate().isBefore(orderDate)) {
            throw new BizException("预计到货日期不能早于采购日期");
        }
        order.setSupplierId(supplier.getId());
        order.setOrderDate(orderDate);
        order.setExpectedDate(request.expectedDate());
        order.setWarehouseId(warehouse.getId());
        order.setSettlementDays(supplier.getSettlementDays());
        order.setRemark(request.remark());

        List<PurchaseOrderLine> lines = new ArrayList<>();
        BigDecimal totalQty = BigDecimal.ZERO;
        BigDecimal netTotal = BigDecimal.ZERO;
        BigDecimal taxTotal = BigDecimal.ZERO;
        BigDecimal grossTotal = BigDecimal.ZERO;
        for (LineRequest lr : request.lines()) {
            Product product = productRepository.findById(lr.productId()).orElseThrow(() -> BizException.notFound("商品不存在，ID=" + lr.productId()));
            if (!"GOODS".equals(product.getProductType())) {
                throw new BizException("采购明细仅支持实物商品：「" + product.getName() + "」为服务类商品");
            }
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
            PurchaseOrderLine line = new PurchaseOrderLine();
            line.setProductId(product.getId());
            line.setSku(product.getSku());
            line.setProductName(product.getName());
            line.setUnit(product.getUnit());
            line.setQuantity(qty);
            line.setUnitPrice(unitPrice);
            line.setTaxRate(taxRate);
            line.setNetAmount(net);
            line.setTaxAmount(tax);
            line.setAmount(amount);
            line.setReceivedQuantity(BigDecimal.ZERO);
            lines.add(line);
            totalQty = totalQty.add(qty);
            netTotal = netTotal.add(net);
            taxTotal = taxTotal.add(tax);
            grossTotal = grossTotal.add(amount);
        }
        if (grossTotal.signum() <= 0) {
            throw new BizException("采购含税金额必须大于 0");
        }
        return new PricedLines(lines, MoneyUtils.qty(totalQty), MoneyUtils.money(netTotal), MoneyUtils.money(taxTotal), MoneyUtils.money(grossTotal));
    }

    private void applyHeader(PurchaseOrder order, PricedLines priced) {
        order.setTotalQuantity(priced.totalQty());
        order.setNetAmount(priced.netAmount());
        order.setTaxAmount(priced.taxAmount());
        order.setTotalAmount(priced.totalAmount());
    }

    private PurchaseOrderView toView(PurchaseOrder o) {
        Partner p = partnerRepository.findById(o.getSupplierId()).orElse(null);
        Warehouse w = warehouseRepository.findById(o.getWarehouseId()).orElse(null);
        return toView(o, p, w, lineRepository.findByOrderIdOrderByIdAsc(o.getId()));
    }

    private PurchaseOrderView toView(PurchaseOrder o, Partner p, Warehouse w, List<PurchaseOrderLine> lines) {
        List<LineView> lineViews = lines.stream().map(l -> new LineView(l.getId(), l.getProductId(), l.getSku(), l.getProductName(),
                l.getUnit(), l.getQuantity(), l.getUnitPrice(), l.getTaxRate(), l.getNetAmount(), l.getTaxAmount(), l.getAmount(),
                l.getReceivedQuantity())).toList();
        return new PurchaseOrderView(o.getId(), o.getOrderNo(), o.getSupplierId(), p == null ? "" : p.getCode(),
                p == null ? "" : p.getName(), o.getOrderDate(), o.getExpectedDate(), o.getStatus(), o.getWarehouseId(),
                w == null ? "" : w.getName(), o.getTotalQuantity(), o.getNetAmount(), o.getTaxAmount(), o.getTotalAmount(),
                o.getBuyer(), o.getRemark(), o.getConfirmedAt(), o.getReceivedDate(), o.getCancelledAt(), o.getCreatedAt(), lineViews);
    }

    private boolean matches(String source, String keyword) {
        return source != null && source.toLowerCase().contains(keyword.toLowerCase());
    }

    public record LineRequest(@NotNull(message = "请选择商品") Long productId,
                              @NotNull(message = "请填写数量") @DecimalMin(value = "0.0001", message = "数量必须大于 0") BigDecimal quantity,
                              @NotNull(message = "请填写单价") @DecimalMin(value = "0", message = "单价不能为负数") BigDecimal unitPrice,
                              @DecimalMin(value = "0", message = "税率不能为负数") @DecimalMax(value = "0.5", message = "税率不合理") BigDecimal taxRate) {
    }

    public record PurchaseOrderRequest(@NotNull(message = "请选择供应商") Long supplierId,
                                       LocalDate orderDate, LocalDate expectedDate, Long warehouseId,
                                       String buyer, String remark,
                                       @NotEmpty(message = "请至少添加一行商品明细") @Valid List<LineRequest> lines) {
    }

    private record PricedLines(List<PurchaseOrderLine> lines, BigDecimal totalQty, BigDecimal netAmount, BigDecimal taxAmount, BigDecimal totalAmount) {
    }

    public record LineView(Long id, Long productId, String sku, String productName, String unit, BigDecimal quantity,
                           BigDecimal unitPrice, BigDecimal taxRate, BigDecimal netAmount, BigDecimal taxAmount,
                           BigDecimal amount, BigDecimal receivedQuantity) {
    }

    public record PurchaseOrderView(Long id, String orderNo, Long supplierId, String supplierCode, String supplierName,
                                    LocalDate orderDate, LocalDate expectedDate, String status, Long warehouseId,
                                    String warehouseName, BigDecimal totalQuantity, BigDecimal netAmount, BigDecimal taxAmount,
                                    BigDecimal totalAmount, String buyer, String remark, LocalDateTime confirmedAt,
                                    LocalDate receivedDate, LocalDateTime cancelledAt, LocalDateTime createdAt, List<LineView> lines) {
    }
}

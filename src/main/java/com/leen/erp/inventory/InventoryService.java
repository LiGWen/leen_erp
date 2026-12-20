package com.leen.erp.inventory;

import com.leen.erp.common.BizException;
import com.leen.erp.common.MoneyUtils;
import com.leen.erp.finance.Account;
import com.leen.erp.finance.LedgerService;
import com.leen.erp.masterdata.Product;
import com.leen.erp.masterdata.ProductRepository;
import com.leen.erp.masterdata.Warehouse;
import com.leen.erp.masterdata.WarehouseRepository;
import com.leen.erp.platform.audit.AuditService;
import com.leen.erp.platform.sequence.SequenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class InventoryService {
    private final StockBalanceRepository balanceRepository;
    private final StockMovementRepository movementRepository;
    private final ProductRepository productRepository;
    private final WarehouseRepository warehouseRepository;
    private final SequenceService sequenceService;
    private final LedgerService ledgerService;
    private final AuditService auditService;

    @Transactional
    public StockMovement increase(Long productId, Long warehouseId, BigDecimal qty, BigDecimal unitCost, String movementType,
                                  String sourceType, Long sourceId, String sourceNo, String remark) {
        return doIncrease(productId, warehouseId, qty, unitCost, movementType, sourceType, sourceId, sourceNo, remark);
    }

    private StockMovement doIncrease(Long productId, Long warehouseId, BigDecimal quantity, BigDecimal unitCost, String movementType,
                                     String sourceType, Long sourceId, String sourceNo, String remark) {
        BigDecimal qty = MoneyUtils.qty(quantity);
        if (qty.signum() <= 0) {
            throw new BizException("入库数量必须大于 0");
        }
        BigDecimal cost = MoneyUtils.cost(unitCost == null ? BigDecimal.ZERO : unitCost);
        if (cost.signum() < 0) {
            throw new BizException("入库成本不能为负数");
        }
        StockBalance balance = getOrCreateLocked(productId, warehouseId);
        BigDecimal before = balance.getQuantity();
        BigDecimal beforeValue = before.multiply(balance.getAvgCost());
        BigDecimal newQty = before.add(qty);
        BigDecimal newAvg = newQty.signum() == 0 ? BigDecimal.ZERO
                : beforeValue.add(qty.multiply(cost)).divide(newQty, 4, RoundingMode.HALF_UP);
        balance.setQuantity(newQty);
        balance.setAvgCost(MoneyUtils.cost(newAvg));
        balance.setLastMovementAt(LocalDateTime.now());
        balanceRepository.save(balance);
        return recordMovement(balance, qty, before, newQty, cost, movementType, sourceType, sourceId, sourceNo, remark);
    }

    /**
     * 扣减可用库存（不处理预占），用于生产领料、盘点减少等场景。
     */
    @Transactional
    public BigDecimal decreaseAvailable(Long productId, Long warehouseId, BigDecimal quantity, String movementType,
                                        String sourceType, Long sourceId, String sourceNo, String remark) {
        BigDecimal qty = MoneyUtils.qty(quantity);
        if (qty.signum() <= 0) {
            throw new BizException("出库数量必须大于 0");
        }
        StockBalance balance = getOrCreateLocked(productId, warehouseId);
        BigDecimal available = balance.getQuantity().subtract(balance.getLockedQuantity());
        if (available.compareTo(qty) < 0) {
            Product product = productRepository.findById(productId).orElse(null);
            throw new BizException(insufficientMessage(product, available, qty));
        }
        BigDecimal before = balance.getQuantity();
        BigDecimal after = before.subtract(qty);
        BigDecimal cost = balance.getAvgCost();
        balance.setQuantity(after);
        balance.setLastMovementAt(LocalDateTime.now());
        balanceRepository.save(balance);
        return recordMovement(balance, qty.negate(), before, after, cost, movementType, sourceType, sourceId, sourceNo, remark).getUnitCost();
    }

    @Transactional
    public void reserve(Long productId, Long warehouseId, BigDecimal quantity, String sourceType, Long sourceId, String sourceNo) {
        BigDecimal qty = MoneyUtils.qty(quantity);
        if (qty.signum() <= 0) {
            return;
        }
        StockBalance balance = getOrCreateLocked(productId, warehouseId);
        BigDecimal available = balance.getQuantity().subtract(balance.getLockedQuantity());
        if (available.compareTo(qty) < 0) {
            Product product = productRepository.findById(productId).orElse(null);
            throw new BizException(insufficientMessage(product, available, qty));
        }
        balance.setLockedQuantity(balance.getLockedQuantity().add(qty));
        balanceRepository.save(balance);
    }

    @Transactional
    public void release(Long productId, Long warehouseId, BigDecimal quantity) {
        BigDecimal qty = MoneyUtils.qty(quantity);
        if (qty.signum() <= 0) {
            return;
        }
        StockBalance balance = getOrCreateLocked(productId, warehouseId);
        if (balance.getLockedQuantity().compareTo(qty) < 0) {
            throw BizException.conflict("预占库存不足，无法释放，请检查单据状态");
        }
        balance.setLockedQuantity(balance.getLockedQuantity().subtract(qty));
        balanceRepository.save(balance);
    }

    /**
     * 发货出库：同时释放预占并扣减现存量，返回加权平均成本。
     */
    @Transactional
    public BigDecimal shipReserved(Long productId, Long warehouseId, BigDecimal quantity, String movementType,
                                   String sourceType, Long sourceId, String sourceNo, String remark) {
        BigDecimal qty = MoneyUtils.qty(quantity);
        if (qty.signum() <= 0) {
            throw new BizException("出库数量必须大于 0");
        }
        StockBalance balance = getOrCreateLocked(productId, warehouseId);
        Product product = productRepository.findById(productId).orElse(null);
        if (balance.getQuantity().compareTo(qty) < 0) {
            throw new BizException(insufficientMessage(product, balance.getQuantity(), qty));
        }
        if (balance.getLockedQuantity().compareTo(qty) < 0) {
            throw BizException.conflict("预占库存不足，无法出库，请先确认订单或检查库存");
        }
        BigDecimal before = balance.getQuantity();
        BigDecimal after = before.subtract(qty);
        BigDecimal cost = balance.getAvgCost();
        balance.setQuantity(after);
        balance.setLockedQuantity(balance.getLockedQuantity().subtract(qty));
        balance.setLastMovementAt(LocalDateTime.now());
        balanceRepository.save(balance);
        recordMovement(balance, qty.negate(), before, after, cost, movementType, sourceType, sourceId, sourceNo, remark);
        return cost;
    }

    @Transactional
    public AdjustResult adjustTo(Long productId, Long warehouseId, BigDecimal targetQuantity, String reason) {
        BigDecimal target = MoneyUtils.qty(targetQuantity);
        if (target.signum() < 0) {
            throw new BizException("目标库存数量不能为负数");
        }
        if (!StringUtils.hasText(reason)) {
            throw new BizException("请填写盘点调整原因");
        }
        Product product = requireGoods(productId);
        requireWarehouse(warehouseId);
        StockBalance balance = getOrCreateLocked(productId, warehouseId);
        if (target.compareTo(balance.getLockedQuantity()) < 0) {
            throw new BizException("目标数量不能低于已预占数量 " + MoneyUtils.qty(balance.getLockedQuantity()).stripTrailingZeros().toPlainString());
        }
        BigDecimal before = balance.getQuantity();
        BigDecimal delta = target.subtract(before);
        String adjustNo = sequenceService.next("ADJ");
        if (delta.signum() == 0) {
            return new AdjustResult(adjustNo, BigDecimal.ZERO, BigDecimal.ZERO, balance.getAvgCost());
        }
        BigDecimal unitCost;
        if (delta.signum() > 0) {
            unitCost = before.signum() > 0 ? balance.getAvgCost()
                    : (product.getStandardCost().signum() > 0 ? product.getStandardCost() : BigDecimal.ZERO);
            balance.setQuantity(target);
            if (before.signum() == 0) {
                balance.setAvgCost(MoneyUtils.cost(unitCost));
            } else if (target.signum() > 0) {
                // 按当前加权成本补货，均价保持不变
                balance.setAvgCost(MoneyUtils.cost(balance.getAvgCost()));
            }
            balance.setLastMovementAt(LocalDateTime.now());
            balanceRepository.save(balance);
            recordMovement(balance, delta, before, target, unitCost, "ADJUST_IN", "STOCK_ADJUST", null, adjustNo, reason);
        } else {
            unitCost = balance.getAvgCost();
            balance.setQuantity(target);
            balance.setLastMovementAt(LocalDateTime.now());
            balanceRepository.save(balance);
            recordMovement(balance, delta, before, target, unitCost, "ADJUST_OUT", "STOCK_ADJUST", null, adjustNo, reason);
        }
        BigDecimal deltaValue = MoneyUtils.money(delta.multiply(unitCost));
        if (deltaValue.signum() != 0) {
            if (delta.signum() > 0) {
                ledgerService.post(LocalDate.now(), "STOCK_ADJUST", null, adjustNo, "存货盘盈调整：" + product.getName(),
                        List.of(ledgerService.debit(Account.INVENTORY, deltaValue, "盘盈入库"),
                                ledgerService.credit(Account.ADJUST, deltaValue, "盘盈收益")));
            } else {
                BigDecimal loss = deltaValue.negate();
                ledgerService.post(LocalDate.now(), "STOCK_ADJUST", null, adjustNo, "存货盘亏调整：" + product.getName(),
                        List.of(ledgerService.debit(Account.ADJUST, loss, "盘亏损失"),
                                ledgerService.credit(Account.INVENTORY, loss, "盘亏出库")));
            }
        }
        auditService.log("库存管理", "STOCK_ADJUST", "PRODUCT", productId,
                "盘点调整 " + product.getSku() + "：" + before.stripTrailingZeros().toPlainString() + " → " + target.stripTrailingZeros().toPlainString(),
                "原因：" + reason + "，单号：" + adjustNo);
        return new AdjustResult(adjustNo, delta, deltaValue, unitCost);
    }

    @Transactional
    public String transfer(Long productId, Long fromWarehouseId, Long toWarehouseId, BigDecimal quantity, String remark) {
        if (fromWarehouseId.equals(toWarehouseId)) {
            throw new BizException("调出仓库与调入仓库不能相同");
        }
        BigDecimal qty = MoneyUtils.qty(quantity);
        if (qty.signum() <= 0) {
            throw new BizException("调拨数量必须大于 0");
        }
        Product product = requireGoods(productId);
        Warehouse from = requireWarehouse(fromWarehouseId);
        Warehouse to = requireWarehouse(toWarehouseId);
        String transferNo = sequenceService.next("TR");
        BigDecimal cost = decreaseAvailable(productId, fromWarehouseId, qty, "TRANSFER_OUT", "STOCK_TRANSFER", null, transferNo,
                "调拨至 " + to.getName() + (StringUtils.hasText(remark) ? "：" + remark : ""));
        doIncrease(productId, toWarehouseId, qty, cost, "TRANSFER_IN", "STOCK_TRANSFER", null, transferNo,
                "由 " + from.getName() + " 调入" + (StringUtils.hasText(remark) ? "：" + remark : ""));
        auditService.log("库存管理", "STOCK_TRANSFER", "PRODUCT", productId,
                "库存调拨 " + product.getSku() + "：" + from.getName() + " → " + to.getName() + "，数量 " + qty.stripTrailingZeros().toPlainString(),
                "调拨单：" + transferNo);
        return transferNo;
    }

    private StockMovement recordMovement(StockBalance balance, BigDecimal signedQty, BigDecimal before, BigDecimal after,
                                         BigDecimal unitCost, String type, String sourceType, Long sourceId, String sourceNo, String remark) {
        StockMovement movement = new StockMovement();
        movement.setMovementNo(sequenceService.next("MV"));
        movement.setProductId(balance.getProductId());
        movement.setWarehouseId(balance.getWarehouseId());
        movement.setMovementType(type);
        movement.setQuantity(MoneyUtils.qty(signedQty));
        movement.setBeforeQty(MoneyUtils.qty(before));
        movement.setAfterQty(MoneyUtils.qty(after));
        movement.setUnitCost(MoneyUtils.cost(unitCost));
        movement.setAmount(MoneyUtils.money(signedQty.multiply(unitCost)));
        movement.setSourceType(sourceType);
        movement.setSourceId(sourceId);
        movement.setSourceNo(sourceNo);
        movement.setOccurredAt(LocalDateTime.now());
        movement.setRemark(remark);
        return movementRepository.save(movement);
    }

    private StockBalance getOrCreateLocked(Long productId, Long warehouseId) {
        requireGoods(productId);
        requireWarehouse(warehouseId);
        return balanceRepository.findForUpdate(productId, warehouseId).orElseGet(() -> {
            StockBalance balance = new StockBalance();
            balance.setProductId(productId);
            balance.setWarehouseId(warehouseId);
            balance.setQuantity(BigDecimal.ZERO);
            balance.setLockedQuantity(BigDecimal.ZERO);
            balance.setAvgCost(BigDecimal.ZERO);
            return balanceRepository.saveAndFlush(balance);
        });
    }

    private Product requireGoods(Long productId) {
        Product product = productRepository.findById(productId).orElseThrow(() -> BizException.notFound("商品不存在"));
        if (!"GOODS".equals(product.getProductType())) {
            throw new BizException("服务类商品「" + product.getName() + "」不参与库存管理");
        }
        return product;
    }

    private Warehouse requireWarehouse(Long warehouseId) {
        return warehouseRepository.findById(warehouseId).orElseThrow(() -> BizException.notFound("仓库不存在"));
    }

    private String insufficientMessage(Product product, BigDecimal available, BigDecimal need) {
        String name = product == null ? "未知商品" : product.getSku() + " " + product.getName();
        return "库存不足：" + name + " 当前可用 " + available.stripTrailingZeros().toPlainString()
                + "，需要 " + need.stripTrailingZeros().toPlainString();
    }

    @Transactional(readOnly = true)
    public List<BalanceView> balances(String keyword, Long warehouseId, boolean lowStock) {
        Map<Long, Product> products = new HashMap<>();
        productRepository.findAll().forEach(p -> products.put(p.getId(), p));
        Map<Long, Warehouse> warehouses = new HashMap<>();
        warehouseRepository.findAll().forEach(w -> warehouses.put(w.getId(), w));
        List<BalanceView> views = new ArrayList<>();
        for (StockBalance b : balanceRepository.findAllByOrderByIdAsc()) {
            Product p = products.get(b.getProductId());
            Warehouse w = warehouses.get(b.getWarehouseId());
            if (p == null || w == null) {
                continue;
            }
            if (warehouseId != null && !warehouseId.equals(w.getId())) {
                continue;
            }
            if (StringUtils.hasText(keyword) && !matches(p.getSku(), keyword) && !matches(p.getName(), keyword)
                    && !matches(w.getName(), keyword) && !matches(p.getCategory(), keyword)) {
                continue;
            }
            String status = stockStatus(p, b.getQuantity());
            if (lowStock && !Set.of("LOW", "OUT").contains(status)) {
                continue;
            }
            BigDecimal available = b.getQuantity().subtract(b.getLockedQuantity());
            views.add(new BalanceView(b.getId(), p.getId(), p.getSku(), p.getName(), p.getCategory(), p.getSpec(), p.getUnit(),
                    w.getId(), w.getName(), b.getQuantity(), b.getLockedQuantity(), available, b.getAvgCost(),
                    MoneyUtils.money(b.getQuantity().multiply(b.getAvgCost())), p.getSafetyStock(), p.getMaxStock(),
                    status, b.getLastMovementAt()));
        }
        views.sort(Comparator.comparingInt((BalanceView v) -> statusPriority(v.stockStatus()))
                .thenComparing(BalanceView::sku));
        return views;
    }

    @Transactional(readOnly = true)
    public InventorySummary summary() {
        List<ProductStockView> stocks = goodsStockViews();
        BigDecimal totalValue = stocks.stream().map(ProductStockView::stockValue).reduce(BigDecimal.ZERO, BigDecimal::add);
        long low = stocks.stream().filter(s -> s.safetyStock().signum() > 0 && s.onHand().signum() > 0 && s.onHand().compareTo(s.safetyStock()) <= 0).count();
        long out = stocks.stream().filter(s -> s.safetyStock().signum() > 0 && s.onHand().signum() <= 0).count();
        long over = stocks.stream().filter(s -> s.maxStock().signum() > 0 && s.onHand().compareTo(s.maxStock()) > 0).count();
        long warehouses = warehouseRepository.findAll().stream().filter(w -> "ACTIVE".equals(w.getStatus())).count();
        return new InventorySummary(MoneyUtils.money(totalValue), stocks.size(), (int) (low + out), (int) low, (int) out, (int) over, (int) warehouses);
    }

    /**
     * 所有 GOODS 商品的跨仓汇总视图，供库存、AI 洞察与补货建议复用。
     */
    @Transactional(readOnly = true)
    public List<ProductStockView> goodsStockViews() {
        Map<Long, List<StockBalance>> byProduct = new HashMap<>();
        for (StockBalance b : balanceRepository.findAll()) {
            byProduct.computeIfAbsent(b.getProductId(), k -> new ArrayList<>()).add(b);
        }
        List<ProductStockView> result = new ArrayList<>();
        for (Product p : productRepository.findAllByOrderByIdAsc()) {
            if (!"GOODS".equals(p.getProductType())) {
                continue;
            }
            List<StockBalance> rows = byProduct.getOrDefault(p.getId(), List.of());
            BigDecimal onHand = BigDecimal.ZERO;
            BigDecimal locked = BigDecimal.ZERO;
            BigDecimal value = BigDecimal.ZERO;
            for (StockBalance b : rows) {
                onHand = onHand.add(b.getQuantity());
                locked = locked.add(b.getLockedQuantity());
                value = value.add(b.getQuantity().multiply(b.getAvgCost()));
            }
            BigDecimal avgCost = onHand.signum() > 0 ? value.divide(onHand, 4, RoundingMode.HALF_UP) : p.getStandardCost();
            result.add(new ProductStockView(p.getId(), p.getSku(), p.getName(), p.getCategory(), p.getUnit(),
                    MoneyUtils.qty(onHand), MoneyUtils.qty(locked), MoneyUtils.qty(onHand.subtract(locked)),
                    MoneyUtils.cost(avgCost), MoneyUtils.money(value), MoneyUtils.qty(p.getSafetyStock()),
                    MoneyUtils.qty(p.getMaxStock()), p.getStandardCost(), p.getPurchasePrice(), p.getStatus()));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public ProductStock productStock(Long productId) {
        List<StockBalance> rows = balanceRepository.findByProductId(productId);
        BigDecimal onHand = BigDecimal.ZERO;
        BigDecimal locked = BigDecimal.ZERO;
        BigDecimal value = BigDecimal.ZERO;
        for (StockBalance b : rows) {
            onHand = onHand.add(b.getQuantity());
            locked = locked.add(b.getLockedQuantity());
            value = value.add(b.getQuantity().multiply(b.getAvgCost()));
        }
        BigDecimal avgCost = onHand.signum() > 0 ? value.divide(onHand, 4, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        return new ProductStock(MoneyUtils.qty(onHand), MoneyUtils.qty(locked), MoneyUtils.qty(onHand.subtract(locked)),
                MoneyUtils.cost(avgCost), MoneyUtils.money(value));
    }

    @Transactional(readOnly = true)
    public List<MovementView> movements(Long productId, Long warehouseId, String type, String keyword, int limit) {
        Map<Long, Product> products = new HashMap<>();
        productRepository.findAll().forEach(p -> products.put(p.getId(), p));
        Map<Long, Warehouse> warehouses = new HashMap<>();
        warehouseRepository.findAll().forEach(w -> warehouses.put(w.getId(), w));
        List<MovementView> result = new ArrayList<>();
        for (StockMovement m : movementRepository.findTop1000ByOrderByIdDesc()) {
            if (productId != null && !productId.equals(m.getProductId())) {
                continue;
            }
            if (warehouseId != null && !warehouseId.equals(m.getWarehouseId())) {
                continue;
            }
            if (StringUtils.hasText(type) && !type.equals(m.getMovementType())) {
                continue;
            }
            Product p = products.get(m.getProductId());
            Warehouse w = warehouses.get(m.getWarehouseId());
            if (StringUtils.hasText(keyword)) {
                boolean hit = matches(p == null ? null : p.getSku(), keyword) || matches(p == null ? null : p.getName(), keyword)
                        || matches(m.getSourceNo(), keyword) || matches(m.getMovementNo(), keyword);
                if (!hit) {
                    continue;
                }
            }
            result.add(new MovementView(m.getId(), m.getMovementNo(), m.getMovementType(), m.getProductId(),
                    p == null ? "" : p.getSku(), p == null ? "" : p.getName(), p == null ? "" : p.getUnit(),
                    m.getWarehouseId(), w == null ? "" : w.getName(), m.getQuantity(), m.getBeforeQty(), m.getAfterQty(),
                    m.getUnitCost(), m.getAmount(), m.getSourceType(), m.getSourceNo(), m.getOccurredAt(), m.getRemark(), m.getCreatedBy()));
            if (result.size() >= Math.max(1, Math.min(limit, 500))) {
                break;
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<StockMovement> movementsSince(LocalDateTime from) {
        return movementRepository.findByOccurredAtAfterOrderByIdAsc(from);
    }

    private String stockStatus(Product product, BigDecimal quantity) {
        if (!"GOODS".equals(product.getProductType())) {
            return "SERVICE";
        }
        if (quantity.signum() <= 0) {
            return "OUT";
        }
        if (product.getSafetyStock().signum() > 0 && quantity.compareTo(product.getSafetyStock()) <= 0) {
            return "LOW";
        }
        if (product.getMaxStock().signum() > 0 && quantity.compareTo(product.getMaxStock()) > 0) {
            return "OVER";
        }
        return "NORMAL";
    }

    private int statusPriority(String status) {
        return switch (status) {
            case "OUT" -> 0;
            case "LOW" -> 1;
            case "OVER" -> 2;
            default -> 3;
        };
    }

    private boolean matches(String source, String keyword) {
        return source != null && source.toLowerCase().contains(keyword.toLowerCase());
    }

    public record BalanceView(Long id, Long productId, String sku, String productName, String category, String spec, String unit,
                              Long warehouseId, String warehouseName, BigDecimal quantity, BigDecimal lockedQuantity,
                              BigDecimal availableQuantity, BigDecimal avgCost, BigDecimal stockValue, BigDecimal safetyStock,
                              BigDecimal maxStock, String stockStatus, LocalDateTime lastMovementAt) {
    }

    public record InventorySummary(BigDecimal totalValue, int skuCount, int lowStockCount, int lowOnlyCount,
                                   int outOfStockCount, int overStockCount, int warehouseCount) {
    }

    public record ProductStockView(Long productId, String sku, String name, String category, String unit,
                                   BigDecimal onHand, BigDecimal locked, BigDecimal available, BigDecimal avgCost,
                                   BigDecimal stockValue, BigDecimal safetyStock, BigDecimal maxStock,
                                   BigDecimal standardCost, BigDecimal purchasePrice, String status) {
    }

    public record ProductStock(BigDecimal onHand, BigDecimal locked, BigDecimal available, BigDecimal avgCost, BigDecimal value) {
    }

    public record MovementView(Long id, String movementNo, String movementType, Long productId, String sku, String productName,
                               String unit, Long warehouseId, String warehouseName, BigDecimal quantity, BigDecimal beforeQty,
                               BigDecimal afterQty, BigDecimal unitCost, BigDecimal amount, String sourceType,
                               String sourceNo, LocalDateTime occurredAt, String remark, String operator) {
    }

    public record AdjustResult(String adjustmentNo, BigDecimal deltaQuantity, BigDecimal deltaValue, BigDecimal unitCost) {
    }
}

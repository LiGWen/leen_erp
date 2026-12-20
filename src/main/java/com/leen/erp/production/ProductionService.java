package com.leen.erp.production;

import com.leen.erp.common.BizException;
import com.leen.erp.common.MoneyUtils;
import com.leen.erp.finance.Account;
import com.leen.erp.finance.LedgerService;
import com.leen.erp.inventory.InventoryService;
import com.leen.erp.masterdata.Product;
import com.leen.erp.masterdata.ProductRepository;
import com.leen.erp.masterdata.Warehouse;
import com.leen.erp.masterdata.WarehouseRepository;
import com.leen.erp.platform.audit.AuditService;
import com.leen.erp.platform.sequence.SequenceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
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
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ProductionService {
    private final BomRepository bomRepository;
    private final BomLineRepository bomLineRepository;
    private final WorkOrderRepository workOrderRepository;
    private final ProductRepository productRepository;
    private final WarehouseRepository warehouseRepository;
    private final InventoryService inventoryService;
    private final LedgerService ledgerService;
    private final SequenceService sequenceService;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public List<BomView> listBoms() {
        Map<Long, Product> products = new HashMap<>();
        productRepository.findAll().forEach(p -> products.put(p.getId(), p));
        Map<Long, List<BomLine>> lines = new HashMap<>();
        for (BomLine line : bomLineRepository.findAll()) {
            lines.computeIfAbsent(line.getBomId(), k -> new ArrayList<>()).add(line);
        }
        Map<Long, Integer> used = new HashMap<>();
        for (WorkOrder wo : workOrderRepository.findAll()) {
            used.merge(wo.getBomId(), 1, Integer::sum);
        }
        return bomRepository.findAllByOrderByIdDesc().stream()
                .map(b -> toBomView(b, products.get(b.getProductId()), lines.getOrDefault(b.getId(), List.of()), products, used.getOrDefault(b.getId(), 0)))
                .toList();
    }

    @Transactional
    public BomView createBom(BomRequest request) {
        String code = request.code().trim().toUpperCase();
        String version = StringUtils.hasText(request.version()) ? request.version().trim() : "V1.0";
        if (bomRepository.existsByCodeAndVersion(code, version)) {
            throw BizException.conflict("BOM 编码 " + code + " 的版本 " + version + " 已存在");
        }
        Bom bom = new Bom();
        bom.setCode(code);
        bom.setVersion(version);
        bom.setActive(request.active() == null || request.active());
        bom.setRemark(request.remark());
        List<BomLine> lines = validateAndBuildBomLines(request, bom);
        bomRepository.save(bom);
        for (BomLine line : lines) {
            line.setBomId(bom.getId());
        }
        bomLineRepository.saveAll(lines);
        auditService.log("生产制造", "CREATE_BOM", "BOM", bom.getId(), "新增 BOM " + bom.getCode() + " " + bom.getVersion());
        return listBoms().stream().filter(b -> b.id().equals(bom.getId())).findFirst().orElseThrow();
    }

    @Transactional
    public BomView updateBom(Long id, BomRequest request) {
        Bom bom = bomRepository.findById(id).orElseThrow(() -> BizException.notFound("BOM 不存在"));
        if (!workOrderRepository.findByBomId(id).isEmpty()) {
            throw BizException.conflict("该 BOM 已被生产工单引用，请新建版本而不是直接修改");
        }
        String code = request.code().trim().toUpperCase();
        String version = StringUtils.hasText(request.version()) ? request.version().trim() : "V1.0";
        if ((!bom.getCode().equals(code) || !bom.getVersion().equals(version)) && bomRepository.existsByCodeAndVersion(code, version)) {
            throw BizException.conflict("BOM 编码 " + code + " 的版本 " + version + " 已存在");
        }
        bom.setCode(code);
        bom.setVersion(version);
        bom.setActive(request.active() == null || request.active());
        bom.setRemark(request.remark());
        List<BomLine> lines = validateAndBuildBomLines(request, bom);
        bomRepository.save(bom);
        bomLineRepository.deleteByBomId(id);
        bomLineRepository.flush();
        for (BomLine line : lines) {
            line.setBomId(bom.getId());
        }
        bomLineRepository.saveAll(lines);
        auditService.log("生产制造", "UPDATE_BOM", "BOM", id, "更新 BOM " + bom.getCode() + " " + bom.getVersion());
        return listBoms().stream().filter(b -> b.id().equals(id)).findFirst().orElseThrow();
    }

    @Transactional
    public BomView toggleBom(Long id) {
        Bom bom = bomRepository.findById(id).orElseThrow(() -> BizException.notFound("BOM 不存在"));
        bom.setActive(!bom.isActive());
        bomRepository.save(bom);
        auditService.log("生产制造", bom.isActive() ? "ENABLE_BOM" : "DISABLE_BOM", "BOM", id,
                (bom.isActive() ? "启用" : "停用") + " BOM " + bom.getCode());
        return listBoms().stream().filter(b -> b.id().equals(id)).findFirst().orElseThrow();
    }

    private List<BomLine> validateAndBuildBomLines(BomRequest request, Bom bom) {
        Product finished = productRepository.findById(request.productId()).orElseThrow(() -> BizException.notFound("成品不存在"));
        if (!"GOODS".equals(finished.getProductType())) {
            throw new BizException("BOM 成品必须是实物商品");
        }
        bom.setProductId(finished.getId());
        Set<Long> seen = new HashSet<>();
        List<BomLine> lines = new ArrayList<>();
        for (BomLineRequest lr : request.lines()) {
            if (lr.productId().equals(finished.getId())) {
                throw new BizException("成品不能作为自身的组件");
            }
            if (!seen.add(lr.productId())) {
                throw new BizException("组件重复，请合并同一物料的数量");
            }
            Product comp = productRepository.findById(lr.productId()).orElseThrow(() -> BizException.notFound("组件物料不存在"));
            if (!"GOODS".equals(comp.getProductType())) {
                throw new BizException("组件必须是实物商品：" + comp.getName());
            }
            BigDecimal qty = MoneyUtils.qty(lr.quantity());
            if (qty.signum() <= 0) {
                throw new BizException("组件「" + comp.getName() + "」用量必须大于 0");
            }
            BomLine line = new BomLine();
            line.setProductId(comp.getId());
            line.setSku(comp.getSku());
            line.setProductName(comp.getName());
            line.setUnit(comp.getUnit());
            line.setQuantity(qty);
            lines.add(line);
        }
        return lines;
    }

    @Transactional(readOnly = true)
    public List<WorkOrderView> listWorkOrders(String status, String keyword) {
        return workOrderRepository.findAllByOrderByIdDesc().stream()
                .filter(wo -> !StringUtils.hasText(status) || wo.getStatus().equals(status))
                .filter(wo -> !StringUtils.hasText(keyword) || matches(wo.getOrderNo(), keyword) || matches(wo.getSku(), keyword)
                        || matches(wo.getProductName(), keyword))
                .map(this::toWorkOrderView).toList();
    }

    @Transactional(readOnly = true)
    public WorkOrderView getWorkOrder(Long id) {
        return toWorkOrderView(getOrder(id));
    }

    @Transactional
    public WorkOrderView createWorkOrder(WorkOrderRequest request) {
        Bom bom = bomRepository.findById(request.bomId()).orElseThrow(() -> BizException.notFound("BOM 不存在"));
        if (!bom.isActive()) {
            throw new BizException("BOM 已停用，不能创建工单");
        }
        Warehouse warehouse = warehouseRepository.findById(request.warehouseId()).orElseThrow(() -> BizException.notFound("仓库不存在"));
        if (!"ACTIVE".equals(warehouse.getStatus())) {
            throw new BizException("仓库已停用");
        }
        BigDecimal qty = MoneyUtils.qty(request.plannedQty());
        if (qty.signum() <= 0) {
            throw new BizException("计划生产数量必须大于 0");
        }
        if (request.plannedStart() != null && request.plannedEnd() != null && request.plannedEnd().isBefore(request.plannedStart())) {
            throw new BizException("计划完工日期不能早于计划开工日期");
        }
        Product product = productRepository.findById(bom.getProductId()).orElseThrow(() -> BizException.notFound("成品不存在"));
        WorkOrder wo = new WorkOrder();
        wo.setOrderNo(sequenceService.next("WO"));
        wo.setBomId(bom.getId());
        wo.setProductId(product.getId());
        wo.setSku(product.getSku());
        wo.setProductName(product.getName());
        wo.setPlannedQty(qty);
        wo.setCompletedQty(BigDecimal.ZERO);
        wo.setWarehouseId(warehouse.getId());
        wo.setStatus("DRAFT");
        wo.setPlannedStart(request.plannedStart());
        wo.setPlannedEnd(request.plannedEnd());
        wo.setRemark(request.remark());
        workOrderRepository.save(wo);
        auditService.log("生产制造", "CREATE_WORK_ORDER", "WORK_ORDER", wo.getId(),
                "创建生产工单 " + wo.getOrderNo() + "：" + product.getName() + " × " + qty.stripTrailingZeros().toPlainString());
        return toWorkOrderView(wo);
    }

    @Transactional
    public WorkOrderView release(Long id) {
        WorkOrder wo = getOrder(id);
        if (!"DRAFT".equals(wo.getStatus())) {
            throw BizException.conflict("只有草稿状态的工单可以下达");
        }
        List<BomLine> lines = bomLineRepository.findByBomIdOrderByIdAsc(wo.getBomId());
        for (BomLine line : lines) {
            BigDecimal need = MoneyUtils.qty(line.getQuantity().multiply(wo.getPlannedQty()));
            inventoryService.reserve(line.getProductId(), wo.getWarehouseId(), need, "WORK_ORDER", wo.getId(), wo.getOrderNo());
        }
        wo.setStatus("RELEASED");
        wo.setReleasedAt(LocalDateTime.now());
        workOrderRepository.save(wo);
        auditService.log("生产制造", "RELEASE_WORK_ORDER", "WORK_ORDER", id, "下达生产工单 " + wo.getOrderNo() + "，已按 BOM 预占组件库存");
        return toWorkOrderView(wo);
    }

    @Transactional
    public WorkOrderView start(Long id) {
        WorkOrder wo = getOrder(id);
        if (!"RELEASED".equals(wo.getStatus())) {
            throw BizException.conflict("只有已下达的工单可以开工");
        }
        wo.setStatus("IN_PROGRESS");
        workOrderRepository.save(wo);
        auditService.log("生产制造", "START_WORK_ORDER", "WORK_ORDER", id, "生产工单 " + wo.getOrderNo() + " 开工");
        return toWorkOrderView(wo);
    }

    @Transactional
    public WorkOrderView complete(Long id, BigDecimal quantity) {
        return completeAt(id, quantity, LocalDate.now());
    }

    /**
     * 指定完工日期，供演示数据初始化使用。支持分批完工，按本次完工数量比例领料并入库。
     */
    @Transactional
    public WorkOrderView completeAt(Long id, BigDecimal quantity, LocalDate completedDate) {
        WorkOrder wo = getOrder(id);
        if (!"RELEASED".equals(wo.getStatus()) && !"IN_PROGRESS".equals(wo.getStatus())) {
            throw BizException.conflict("只有已下达或生产中的工单可以完工");
        }
        BigDecimal qty = MoneyUtils.qty(quantity);
        BigDecimal remaining = wo.getPlannedQty().subtract(wo.getCompletedQty());
        if (qty.signum() <= 0) {
            throw new BizException("完工数量必须大于 0");
        }
        if (qty.compareTo(remaining) > 0) {
            throw new BizException("完工数量不能超过剩余计划数量 " + remaining.stripTrailingZeros().toPlainString());
        }
        Product product = productRepository.findById(wo.getProductId()).orElseThrow(() -> BizException.notFound("成品不存在"));
        List<BomLine> lines = bomLineRepository.findByBomIdOrderByIdAsc(wo.getBomId());
        BigDecimal totalMaterialCost = BigDecimal.ZERO;
        for (BomLine line : lines) {
            BigDecimal consumeQty = MoneyUtils.qty(line.getQuantity().multiply(qty));
            BigDecimal unitCost = inventoryService.shipReserved(line.getProductId(), wo.getWarehouseId(), consumeQty,
                    "PRODUCTION_ISSUE", "WORK_ORDER", wo.getId(), wo.getOrderNo(),
                    "生产领料 " + wo.getOrderNo() + " / " + wo.getProductName());
            totalMaterialCost = totalMaterialCost.add(unitCost.multiply(consumeQty));
        }
        totalMaterialCost = MoneyUtils.money(totalMaterialCost);
        BigDecimal receiptUnitCost = totalMaterialCost.signum() > 0
                ? totalMaterialCost.divide(qty, 4, RoundingMode.HALF_UP)
                : product.getStandardCost();
        inventoryService.increase(product.getId(), wo.getWarehouseId(), qty, receiptUnitCost, "PRODUCTION_RECEIPT",
                "WORK_ORDER", wo.getId(), wo.getOrderNo(), "完工入库 " + wo.getOrderNo());
        BigDecimal ledgerValue = MoneyUtils.money(receiptUnitCost.multiply(qty));
        if (ledgerValue.signum() > 0) {
            ledgerService.post(completedDate == null ? LocalDate.now() : completedDate, "WORK_ORDER", wo.getId(), wo.getOrderNo(),
                    "生产完工入库：" + wo.getOrderNo(), List.of(
                            ledgerService.debit(Account.INVENTORY, ledgerValue, "产成品入库 " + product.getName()),
                            ledgerService.credit(Account.INVENTORY, ledgerValue, "生产领用组件结转")));
        }
        wo.setCompletedQty(MoneyUtils.qty(wo.getCompletedQty().add(qty)));
        wo.setMaterialCost(MoneyUtils.money(wo.getMaterialCost().add(totalMaterialCost)));
        if (wo.getCompletedQty().compareTo(wo.getPlannedQty()) >= 0) {
            wo.setStatus("COMPLETED");
            wo.setCompletedAt(LocalDateTime.now());
            wo.setCompletedDate(completedDate == null ? LocalDate.now() : completedDate);
        } else {
            wo.setStatus("IN_PROGRESS");
        }
        workOrderRepository.save(wo);
        auditService.log("生产制造", "COMPLETE_WORK_ORDER", "WORK_ORDER", id,
                "生产工单 " + wo.getOrderNo() + " 完工入库 " + qty.stripTrailingZeros().toPlainString() + "，领料成本 ¥" + totalMaterialCost);
        return toWorkOrderView(wo);
    }

    @Transactional
    public WorkOrderView cancel(Long id) {
        WorkOrder wo = getOrder(id);
        if ("COMPLETED".equals(wo.getStatus()) || "CANCELLED".equals(wo.getStatus())) {
            throw BizException.conflict("已完工或已取消的工单不能取消");
        }
        if ("RELEASED".equals(wo.getStatus()) || "IN_PROGRESS".equals(wo.getStatus())) {
            BigDecimal remaining = wo.getPlannedQty().subtract(wo.getCompletedQty());
            if (remaining.signum() > 0) {
                for (BomLine line : bomLineRepository.findByBomIdOrderByIdAsc(wo.getBomId())) {
                    inventoryService.release(line.getProductId(), wo.getWarehouseId(), MoneyUtils.qty(line.getQuantity().multiply(remaining)));
                }
            }
        }
        wo.setStatus("CANCELLED");
        workOrderRepository.save(wo);
        auditService.log("生产制造", "CANCEL_WORK_ORDER", "WORK_ORDER", id, "取消生产工单 " + wo.getOrderNo() + "，释放剩余预占物料");
        return toWorkOrderView(wo);
    }

    @Transactional(readOnly = true)
    public ProductionOverview overview() {
        List<WorkOrder> orders = workOrderRepository.findAll();
        YearMonth month = YearMonth.now();
        int completedThisMonth = 0;
        BigDecimal qtyThisMonth = BigDecimal.ZERO;
        int draft = 0, released = 0, inProgress = 0, completed = 0, cancelled = 0;
        for (WorkOrder wo : orders) {
            switch (wo.getStatus()) {
                case "DRAFT" -> draft++;
                case "RELEASED" -> released++;
                case "IN_PROGRESS" -> inProgress++;
                case "COMPLETED" -> completed++;
                case "CANCELLED" -> cancelled++;
                default -> { }
            }
            if ("COMPLETED".equals(wo.getStatus()) && wo.getCompletedDate() != null && YearMonth.from(wo.getCompletedDate()).equals(month)) {
                completedThisMonth++;
                qtyThisMonth = qtyThisMonth.add(wo.getCompletedQty());
            }
        }
        List<Bom> boms = bomRepository.findAll();
        return new ProductionOverview(orders.size(), draft, released, inProgress, completed, cancelled, completedThisMonth,
                MoneyUtils.qty(qtyThisMonth), boms.size(), (int) boms.stream().filter(Bom::isActive).count());
    }

    public WorkOrder getOrder(Long id) {
        return workOrderRepository.findById(id).orElseThrow(() -> BizException.notFound("生产工单不存在"));
    }

    private BomView toBomView(Bom bom, Product finished, List<BomLine> lines, Map<Long, Product> products, int workOrderCount) {
        BigDecimal unitCost = BigDecimal.ZERO;
        BigDecimal standardCost = BigDecimal.ZERO;
        List<BomLineView> lineViews = new ArrayList<>();
        for (BomLine line : lines) {
            Product comp = products.get(line.getProductId());
            if (comp == null) {
                continue;
            }
            InventoryService.ProductStock stock = inventoryService.productStock(comp.getId());
            BigDecimal compCost = stock.avgCost().signum() > 0 ? stock.avgCost() : comp.getStandardCost();
            unitCost = unitCost.add(compCost.multiply(line.getQuantity()));
            standardCost = standardCost.add(comp.getStandardCost().multiply(line.getQuantity()));
            lineViews.add(new BomLineView(line.getId(), comp.getId(), comp.getSku(), comp.getName(), comp.getUnit(),
                    line.getQuantity(), MoneyUtils.cost(compCost), MoneyUtils.money(compCost.multiply(line.getQuantity())), stock.available()));
        }
        BigDecimal salePrice = finished == null ? BigDecimal.ZERO : finished.getSalePrice();
        BigDecimal margin = salePrice.signum() > 0 && unitCost.signum() > 0
                ? salePrice.subtract(unitCost).divide(salePrice, 4, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        return new BomView(bom.getId(), bom.getCode(), bom.getProductId(), finished == null ? "" : finished.getSku(),
                finished == null ? "" : finished.getName(), finished == null ? "" : finished.getUnit(), bom.getVersion(), bom.isActive(),
                bom.getRemark(), MoneyUtils.cost(unitCost), MoneyUtils.cost(standardCost), salePrice, margin, workOrderCount, lineViews);
    }

    private WorkOrderView toWorkOrderView(WorkOrder wo) {
        Warehouse warehouse = warehouseRepository.findById(wo.getWarehouseId()).orElse(null);
        Bom bom = bomRepository.findById(wo.getBomId()).orElse(null);
        List<RequirementView> requirements = new ArrayList<>();
        if (bom != null) {
            for (BomLine line : bomLineRepository.findByBomIdOrderByIdAsc(bom.getId())) {
                InventoryService.ProductStock stock = inventoryService.productStock(line.getProductId());
                requirements.add(new RequirementView(line.getProductId(), line.getSku(), line.getProductName(), line.getUnit(),
                        MoneyUtils.qty(line.getQuantity().multiply(wo.getPlannedQty())),
                        MoneyUtils.qty(line.getQuantity().multiply(wo.getCompletedQty())),
                        stock.available(), stock.locked(), MoneyUtils.cost(line.getQuantity())));
            }
        }
        return new WorkOrderView(wo.getId(), wo.getOrderNo(), wo.getBomId(), bom == null ? "" : bom.getCode(), wo.getProductId(),
                wo.getSku(), wo.getProductName(), wo.getPlannedQty(), wo.getCompletedQty(), wo.getWarehouseId(),
                warehouse == null ? "" : warehouse.getName(), wo.getStatus(), wo.getPlannedStart(), wo.getPlannedEnd(),
                wo.getReleasedAt(), wo.getCompletedAt(), wo.getCompletedDate(), wo.getMaterialCost(), wo.getRemark(), wo.getCreatedAt(), requirements);
    }

    private boolean matches(String source, String keyword) {
        return source != null && source.toLowerCase().contains(keyword.toLowerCase());
    }

    public record BomLineRequest(@NotNull(message = "请选择组件物料") Long productId,
                                 @NotNull(message = "请填写单位用量") @DecimalMin(value = "0.0001", message = "单位用量必须大于 0") BigDecimal quantity) {
    }

    public record BomRequest(@NotBlank(message = "请填写 BOM 编码") String code,
                             @NotNull(message = "请选择成品") Long productId,
                             String version, Boolean active, String remark,
                             @NotEmpty(message = "请至少添加一个组件物料") @Valid List<BomLineRequest> lines) {
    }

    public record BomLineView(Long id, Long productId, String sku, String productName, String unit, BigDecimal quantity,
                              BigDecimal unitCost, BigDecimal lineCost, BigDecimal availableQty) {
    }

    public record BomView(Long id, String code, Long productId, String sku, String productName, String unit, String version,
                          boolean active, String remark, BigDecimal unitCost, BigDecimal standardCost, BigDecimal salePrice,
                          BigDecimal grossMargin, int workOrderCount, List<BomLineView> lines) {
    }

    public record WorkOrderRequest(@NotNull(message = "请选择 BOM") Long bomId,
                                   @NotNull(message = "请填写计划数量") @DecimalMin(value = "0.0001", message = "计划数量必须大于 0") BigDecimal plannedQty,
                                   @NotNull(message = "请选择生产仓库") Long warehouseId,
                                   LocalDate plannedStart, LocalDate plannedEnd, String remark) {
    }

    public record RequirementView(Long productId, String sku, String productName, String unit, BigDecimal requiredQty,
                                  BigDecimal issuedQty, BigDecimal availableQty, BigDecimal reservedQty, BigDecimal unitQuantity) {
    }

    public record WorkOrderView(Long id, String orderNo, Long bomId, String bomCode, Long productId, String sku, String productName,
                                BigDecimal plannedQty, BigDecimal completedQty, Long warehouseId, String warehouseName, String status,
                                LocalDate plannedStart, LocalDate plannedEnd, LocalDateTime releasedAt, LocalDateTime completedAt,
                                LocalDate completedDate, BigDecimal materialCost, String remark, LocalDateTime createdAt,
                                List<RequirementView> requirements) {
    }

    public record ProductionOverview(int total, int draft, int released, int inProgress, int completed, int cancelled,
                                     int completedThisMonth, BigDecimal completedQtyThisMonth, int bomCount, int activeBomCount) {
    }
}

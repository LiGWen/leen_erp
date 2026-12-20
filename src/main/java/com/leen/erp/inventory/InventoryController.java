package com.leen.erp.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {
    private final InventoryService inventoryService;

    @GetMapping("/balances")
    @PreAuthorize("hasAuthority('inventory:view')")
    public List<InventoryService.BalanceView> balances(@RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false) Long warehouseId,
                                                       @RequestParam(defaultValue = "false") boolean lowStock) {
        return inventoryService.balances(keyword, warehouseId, lowStock);
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('inventory:view')")
    public InventoryService.InventorySummary summary() {
        return inventoryService.summary();
    }

    @GetMapping("/movements")
    @PreAuthorize("hasAuthority('inventory:view')")
    public List<InventoryService.MovementView> movements(@RequestParam(required = false) Long productId,
                                                         @RequestParam(required = false) Long warehouseId,
                                                         @RequestParam(required = false) String type,
                                                         @RequestParam(required = false) String keyword,
                                                         @RequestParam(defaultValue = "200") int limit) {
        return inventoryService.movements(productId, warehouseId, type, keyword, limit);
    }

    @PostMapping("/adjustments")
    @PreAuthorize("hasAuthority('inventory:manage')")
    public InventoryService.AdjustResult adjust(@Valid @RequestBody AdjustRequest request) {
        return inventoryService.adjustTo(request.productId(), request.warehouseId(), request.targetQuantity(), request.reason());
    }

    @PostMapping("/transfers")
    @PreAuthorize("hasAuthority('inventory:manage')")
    public Map<String, String> transfer(@Valid @RequestBody TransferRequest request) {
        String transferNo = inventoryService.transfer(request.productId(), request.fromWarehouseId(), request.toWarehouseId(),
                request.quantity(), request.remark());
        return Map.of("transferNo", transferNo);
    }

    public record AdjustRequest(@NotNull(message = "请选择商品") Long productId,
                                @NotNull(message = "请选择仓库") Long warehouseId,
                                @NotNull(message = "请填写盘点后数量") @DecimalMin(value = "0", message = "目标数量不能为负数") BigDecimal targetQuantity,
                                @NotBlank(message = "请填写调整原因") String reason) {
    }

    public record TransferRequest(@NotNull(message = "请选择商品") Long productId,
                                  @NotNull(message = "请选择调出仓库") Long fromWarehouseId,
                                  @NotNull(message = "请选择调入仓库") Long toWarehouseId,
                                  @NotNull(message = "请填写调拨数量") @DecimalMin(value = "0.0001", message = "调拨数量必须大于 0") BigDecimal quantity,
                                  String remark) {
    }
}

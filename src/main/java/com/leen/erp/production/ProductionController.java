package com.leen.erp.production;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/production")
@RequiredArgsConstructor
public class ProductionController {
    private final ProductionService productionService;

    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('production:view')")
    public ProductionService.ProductionOverview overview() {
        return productionService.overview();
    }

    @GetMapping("/boms")
    @PreAuthorize("hasAuthority('production:view')")
    public List<ProductionService.BomView> boms() {
        return productionService.listBoms();
    }

    @PostMapping("/boms")
    @PreAuthorize("hasAuthority('production:manage')")
    public ProductionService.BomView createBom(@Valid @RequestBody ProductionService.BomRequest request) {
        return productionService.createBom(request);
    }

    @PutMapping("/boms/{id}")
    @PreAuthorize("hasAuthority('production:manage')")
    public ProductionService.BomView updateBom(@PathVariable Long id, @Valid @RequestBody ProductionService.BomRequest request) {
        return productionService.updateBom(id, request);
    }

    @PostMapping("/boms/{id}/toggle")
    @PreAuthorize("hasAuthority('production:manage')")
    public ProductionService.BomView toggleBom(@PathVariable Long id) {
        return productionService.toggleBom(id);
    }

    @GetMapping("/work-orders")
    @PreAuthorize("hasAuthority('production:view')")
    public List<ProductionService.WorkOrderView> workOrders(@RequestParam(required = false) String status,
                                                            @RequestParam(required = false) String keyword) {
        return productionService.listWorkOrders(status, keyword);
    }

    @GetMapping("/work-orders/{id}")
    @PreAuthorize("hasAuthority('production:view')")
    public ProductionService.WorkOrderView workOrder(@PathVariable Long id) {
        return productionService.getWorkOrder(id);
    }

    @PostMapping("/work-orders")
    @PreAuthorize("hasAuthority('production:manage')")
    public ProductionService.WorkOrderView createWorkOrder(@Valid @RequestBody ProductionService.WorkOrderRequest request) {
        return productionService.createWorkOrder(request);
    }

    @PostMapping("/work-orders/{id}/release")
    @PreAuthorize("hasAuthority('production:manage')")
    public ProductionService.WorkOrderView release(@PathVariable Long id) {
        return productionService.release(id);
    }

    @PostMapping("/work-orders/{id}/start")
    @PreAuthorize("hasAuthority('production:manage')")
    public ProductionService.WorkOrderView start(@PathVariable Long id) {
        return productionService.start(id);
    }

    @PostMapping("/work-orders/{id}/complete")
    @PreAuthorize("hasAuthority('production:manage')")
    public ProductionService.WorkOrderView complete(@PathVariable Long id, @Valid @RequestBody CompleteRequest request) {
        return productionService.complete(id, request.quantity());
    }

    @PostMapping("/work-orders/{id}/cancel")
    @PreAuthorize("hasAuthority('production:manage')")
    public ProductionService.WorkOrderView cancel(@PathVariable Long id) {
        return productionService.cancel(id);
    }

    public record CompleteRequest(@NotNull(message = "请填写完工数量") @DecimalMin(value = "0.0001", message = "完工数量必须大于 0") BigDecimal quantity) {
    }
}

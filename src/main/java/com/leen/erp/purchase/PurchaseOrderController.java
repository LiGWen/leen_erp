package com.leen.erp.purchase;

import jakarta.validation.Valid;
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

import java.util.List;

@RestController
@RequestMapping("/api/purchase/orders")
@RequiredArgsConstructor
public class PurchaseOrderController {
    private final PurchaseOrderService orderService;

    @GetMapping
    @PreAuthorize("hasAuthority('purchase:view')")
    public List<PurchaseOrderService.PurchaseOrderView> list(@RequestParam(required = false) String status,
                                                             @RequestParam(required = false) String keyword,
                                                             @RequestParam(required = false) Long supplierId) {
        return orderService.list(status, keyword, supplierId);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('purchase:view')")
    public PurchaseOrderService.PurchaseOrderView get(@PathVariable Long id) {
        return orderService.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('purchase:manage')")
    public PurchaseOrderService.PurchaseOrderView create(@Valid @RequestBody PurchaseOrderService.PurchaseOrderRequest request) {
        return orderService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('purchase:manage')")
    public PurchaseOrderService.PurchaseOrderView update(@PathVariable Long id, @Valid @RequestBody PurchaseOrderService.PurchaseOrderRequest request) {
        return orderService.update(id, request);
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('purchase:manage')")
    public PurchaseOrderService.PurchaseOrderView confirm(@PathVariable Long id) {
        return orderService.confirm(id);
    }

    @PostMapping("/{id}/receive")
    @PreAuthorize("hasAuthority('purchase:manage')")
    public PurchaseOrderService.PurchaseOrderView receive(@PathVariable Long id) {
        return orderService.receive(id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('purchase:manage')")
    public PurchaseOrderService.PurchaseOrderView cancel(@PathVariable Long id) {
        return orderService.cancel(id);
    }
}

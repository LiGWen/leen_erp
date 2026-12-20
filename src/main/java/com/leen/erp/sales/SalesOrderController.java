package com.leen.erp.sales;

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
@RequestMapping("/api/sales/orders")
@RequiredArgsConstructor
public class SalesOrderController {
    private final SalesOrderService orderService;

    @GetMapping
    @PreAuthorize("hasAuthority('sales:view')")
    public List<SalesOrderService.SalesOrderView> list(@RequestParam(required = false) String status,
                                                       @RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false) Long customerId) {
        return orderService.list(status, keyword, customerId);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('sales:view')")
    public SalesOrderService.SalesOrderView get(@PathVariable Long id) {
        return orderService.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('sales:manage')")
    public SalesOrderService.SalesOrderView create(@Valid @RequestBody SalesOrderService.SalesOrderRequest request) {
        return orderService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('sales:manage')")
    public SalesOrderService.SalesOrderView update(@PathVariable Long id, @Valid @RequestBody SalesOrderService.SalesOrderRequest request) {
        return orderService.update(id, request);
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('sales:manage')")
    public SalesOrderService.SalesOrderView confirm(@PathVariable Long id) {
        return orderService.confirm(id);
    }

    @PostMapping("/{id}/ship")
    @PreAuthorize("hasAuthority('sales:manage')")
    public SalesOrderService.SalesOrderView ship(@PathVariable Long id) {
        return orderService.ship(id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('sales:manage')")
    public SalesOrderService.SalesOrderView cancel(@PathVariable Long id) {
        return orderService.cancel(id);
    }
}

package com.leen.erp.masterdata;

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
@RequestMapping("/api")
@RequiredArgsConstructor
public class MasterDataController {
    private final PartnerService partnerService;
    private final ProductService productService;
    private final WarehouseService warehouseService;

    @GetMapping("/partners")
    @PreAuthorize("hasAuthority('master:view')")
    public List<PartnerService.PartnerDto> partners(@RequestParam(required = false) String type,
                                                    @RequestParam(required = false) String keyword,
                                                    @RequestParam(required = false) String status) {
        return partnerService.list(type, keyword, status);
    }

    @PostMapping("/partners")
    @PreAuthorize("hasAuthority('master:manage')")
    public PartnerService.PartnerDto createPartner(@Valid @RequestBody PartnerService.PartnerRequest request) {
        return partnerService.create(request);
    }

    @PutMapping("/partners/{id}")
    @PreAuthorize("hasAuthority('master:manage')")
    public PartnerService.PartnerDto updatePartner(@PathVariable Long id, @Valid @RequestBody PartnerService.PartnerRequest request) {
        return partnerService.update(id, request);
    }

    @GetMapping("/products")
    @PreAuthorize("hasAuthority('master:view')")
    public List<ProductService.ProductDto> products(@RequestParam(required = false) String keyword,
                                                    @RequestParam(required = false) String category,
                                                    @RequestParam(required = false) String type,
                                                    @RequestParam(required = false) String status) {
        return productService.list(keyword, category, type, status);
    }

    @GetMapping("/products/categories")
    @PreAuthorize("hasAuthority('master:view')")
    public List<String> categories() {
        return productService.categories();
    }

    @PostMapping("/products")
    @PreAuthorize("hasAuthority('master:manage')")
    public ProductService.ProductDto createProduct(@Valid @RequestBody ProductService.ProductRequest request) {
        return productService.create(request);
    }

    @PutMapping("/products/{id}")
    @PreAuthorize("hasAuthority('master:manage')")
    public ProductService.ProductDto updateProduct(@PathVariable Long id, @Valid @RequestBody ProductService.ProductRequest request) {
        return productService.update(id, request);
    }

    @GetMapping("/warehouses")
    @PreAuthorize("hasAuthority('master:view')")
    public List<Warehouse> warehouses() {
        return warehouseService.list();
    }

    @PostMapping("/warehouses")
    @PreAuthorize("hasAuthority('master:manage')")
    public Warehouse createWarehouse(@Valid @RequestBody WarehouseService.WarehouseRequest request) {
        return warehouseService.create(request);
    }

    @PutMapping("/warehouses/{id}")
    @PreAuthorize("hasAuthority('master:manage')")
    public Warehouse updateWarehouse(@PathVariable Long id, @Valid @RequestBody WarehouseService.WarehouseRequest request) {
        return warehouseService.update(id, request);
    }
}

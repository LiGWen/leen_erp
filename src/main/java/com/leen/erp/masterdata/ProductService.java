package com.leen.erp.masterdata;

import com.leen.erp.common.BizException;
import com.leen.erp.common.MoneyUtils;
import com.leen.erp.platform.audit.AuditService;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ProductService {
    private static final Set<String> TYPES = Set.of("GOODS", "SERVICE");
    private final ProductRepository repository;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public List<ProductDto> list(String keyword, String category, String type, String status) {
        return repository.findAllByOrderByIdAsc().stream()
                .filter(p -> !StringUtils.hasText(category) || category.equals(p.getCategory()))
                .filter(p -> !StringUtils.hasText(type) || type.equals(p.getProductType()))
                .filter(p -> !StringUtils.hasText(status) || status.equals(p.getStatus()))
                .filter(p -> !StringUtils.hasText(keyword) || contains(p.getSku(), keyword) || contains(p.getName(), keyword)
                        || contains(p.getCategory(), keyword) || contains(p.getSpec(), keyword))
                .map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<String> categories() {
        return repository.findAllByOrderByIdAsc().stream().map(Product::getCategory)
                .filter(StringUtils::hasText).distinct().sorted().toList();
    }

    @Transactional(readOnly = true)
    public Product getEntity(Long id) {
        return repository.findById(id).orElseThrow(() -> BizException.notFound("商品不存在"));
    }

    @Transactional
    public ProductDto create(ProductRequest request) {
        validate(request);
        String sku = request.sku().trim().toUpperCase();
        if (repository.existsBySku(sku)) {
            throw BizException.conflict("商品编码 " + sku + " 已存在");
        }
        Product product = new Product();
        product.setSku(sku);
        apply(product, request);
        repository.save(product);
        auditService.log("基础资料", "CREATE_PRODUCT", "PRODUCT", product.getId(), "新增商品 " + product.getSku() + " " + product.getName());
        return toDto(product);
    }

    @Transactional
    public ProductDto update(Long id, ProductRequest request) {
        validate(request);
        Product product = getEntity(id);
        String sku = request.sku().trim().toUpperCase();
        if (!product.getSku().equals(sku) && repository.existsBySku(sku)) {
            throw BizException.conflict("商品编码 " + sku + " 已存在");
        }
        product.setSku(sku);
        apply(product, request);
        repository.save(product);
        auditService.log("基础资料", "UPDATE_PRODUCT", "PRODUCT", id, "更新商品 " + product.getSku() + " " + product.getName());
        return toDto(product);
    }

    private void validate(ProductRequest request) {
        if (!TYPES.contains(request.productType())) {
            throw new BizException("商品类型不合法");
        }
        if (request.salePrice().signum() < 0 || request.purchasePrice().signum() < 0 || MoneyUtils.nz(request.standardCost()).signum() < 0) {
            throw new BizException("价格与成本不能为负数");
        }
        if (MoneyUtils.nz(request.safetyStock()).signum() < 0 || MoneyUtils.nz(request.maxStock()).signum() < 0) {
            throw new BizException("库存阈值不能为负数");
        }
        if (request.maxStock() != null && request.safetyStock() != null && request.maxStock().compareTo(request.safetyStock()) < 0
                && request.maxStock().signum() > 0) {
            throw new BizException("库存上限不能小于安全库存");
        }
    }

    private void apply(Product product, ProductRequest request) {
        product.setName(request.name().trim());
        product.setCategory(request.category());
        product.setSpec(request.spec());
        product.setUnit(request.unit());
        product.setProductType(request.productType());
        product.setSalePrice(MoneyUtils.money(request.salePrice()));
        product.setPurchasePrice(MoneyUtils.money(request.purchasePrice()));
        product.setStandardCost(MoneyUtils.cost(request.standardCost()));
        product.setTaxRate(request.taxRate() == null ? new BigDecimal("0.13") : request.taxRate());
        product.setSafetyStock(MoneyUtils.qty(request.safetyStock()));
        product.setMaxStock(MoneyUtils.qty(request.maxStock()));
        product.setStatus(StringUtils.hasText(request.status()) ? request.status() : "ACTIVE");
        product.setRemark(request.remark());
    }

    public ProductDto toDto(Product p) {
        return new ProductDto(p.getId(), p.getSku(), p.getName(), p.getCategory(), p.getSpec(), p.getUnit(),
                p.getProductType(), p.getSalePrice(), p.getPurchasePrice(), p.getStandardCost(), p.getTaxRate(),
                p.getSafetyStock(), p.getMaxStock(), p.getStatus(), p.getRemark());
    }

    private boolean contains(String source, String keyword) {
        return source != null && source.toLowerCase().contains(keyword.toLowerCase());
    }

    public record ProductRequest(@NotBlank(message = "请填写商品编码") String sku,
                                 @NotBlank(message = "请填写商品名称") String name,
                                 String category, String spec, String unit,
                                 @NotBlank(message = "请选择商品类型") String productType,
                                 @NotNull(message = "请填写销售价") @DecimalMin(value = "0", message = "销售价不能为负") BigDecimal salePrice,
                                 @NotNull(message = "请填写采购价") @DecimalMin(value = "0", message = "采购价不能为负") BigDecimal purchasePrice,
                                 @DecimalMin(value = "0", message = "标准成本不能为负") BigDecimal standardCost,
                                 @DecimalMin(value = "0", message = "税率不能为负") @DecimalMax(value = "0.5", message = "税率不合理") BigDecimal taxRate,
                                 @DecimalMin(value = "0", message = "安全库存不能为负") BigDecimal safetyStock,
                                 @DecimalMin(value = "0", message = "库存上限不能为负") BigDecimal maxStock,
                                 String status, String remark) {
    }

    public record ProductDto(Long id, String sku, String name, String category, String spec, String unit,
                             String productType, BigDecimal salePrice, BigDecimal purchasePrice, BigDecimal standardCost,
                             BigDecimal taxRate, BigDecimal safetyStock, BigDecimal maxStock, String status, String remark) {
        public boolean isGoods() {
            return Objects.equals(productType, "GOODS");
        }
    }
}

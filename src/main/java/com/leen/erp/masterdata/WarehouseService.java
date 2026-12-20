package com.leen.erp.masterdata;

import com.leen.erp.common.BizException;
import com.leen.erp.platform.audit.AuditService;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class WarehouseService {
    private final WarehouseRepository repository;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public List<Warehouse> list() {
        return repository.findAllByOrderByIdAsc();
    }

    @Transactional(readOnly = true)
    public Warehouse getEntity(Long id) {
        return repository.findById(id).orElseThrow(() -> BizException.notFound("仓库不存在"));
    }

    @Transactional(readOnly = true)
    public Warehouse getDefault() {
        return repository.findFirstByDefaultFlagTrue().orElseGet(() -> repository.findAllByOrderByIdAsc().stream().findFirst()
                .orElseThrow(() -> BizException.notFound("请先配置仓库")));
    }

    @Transactional
    public Warehouse create(WarehouseRequest request) {
        String code = request.code().trim().toUpperCase();
        if (repository.existsByCode(code)) {
            throw BizException.conflict("仓库编码已存在");
        }
        Warehouse warehouse = new Warehouse();
        warehouse.setCode(code);
        apply(warehouse, request);
        if (warehouse.isDefaultFlag()) {
            clearOtherDefaults(null);
        }
        repository.save(warehouse);
        auditService.log("基础资料", "CREATE_WAREHOUSE", "WAREHOUSE", warehouse.getId(), "新增仓库 " + warehouse.getName());
        return warehouse;
    }

    @Transactional
    public Warehouse update(Long id, WarehouseRequest request) {
        Warehouse warehouse = getEntity(id);
        String code = request.code().trim().toUpperCase();
        if (!warehouse.getCode().equals(code) && repository.existsByCode(code)) {
            throw BizException.conflict("仓库编码已存在");
        }
        warehouse.setCode(code);
        apply(warehouse, request);
        if (warehouse.isDefaultFlag()) {
            clearOtherDefaults(id);
        }
        repository.save(warehouse);
        auditService.log("基础资料", "UPDATE_WAREHOUSE", "WAREHOUSE", id, "更新仓库 " + warehouse.getName());
        return warehouse;
    }

    private void clearOtherDefaults(Long keepId) {
        for (Warehouse other : repository.findAll()) {
            if (!other.getId().equals(keepId) && other.isDefaultFlag()) {
                other.setDefaultFlag(false);
                repository.save(other);
            }
        }
    }

    private void apply(Warehouse warehouse, WarehouseRequest request) {
        warehouse.setName(request.name().trim());
        warehouse.setLocation(request.location());
        warehouse.setManager(request.manager());
        warehouse.setPhone(request.phone());
        warehouse.setDefaultFlag(request.defaultFlag());
        warehouse.setStatus(StringUtils.hasText(request.status()) ? request.status() : "ACTIVE");
        warehouse.setRemark(request.remark());
    }

    public record WarehouseRequest(@NotBlank(message = "请填写仓库编码") String code,
                                   @NotBlank(message = "请填写仓库名称") String name,
                                   String location, String manager, String phone, boolean defaultFlag, String status, String remark) {
    }
}

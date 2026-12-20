package com.leen.erp.masterdata;

import com.leen.erp.common.BizException;
import com.leen.erp.common.MoneyUtils;
import com.leen.erp.platform.audit.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PartnerService {
    private static final Set<String> TYPES = Set.of("CUSTOMER", "SUPPLIER", "BOTH");
    private static final Set<String> STATUSES = Set.of("ACTIVE", "INACTIVE");
    private final PartnerRepository repository;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public List<PartnerDto> list(String type, String keyword, String status) {
        return repository.findAllByOrderByIdAsc().stream()
                .filter(p -> !StringUtils.hasText(type) || p.getType().equals(type) || p.getType().equals("BOTH"))
                .filter(p -> !StringUtils.hasText(status) || p.getStatus().equals(status))
                .filter(p -> !StringUtils.hasText(keyword) || contains(p.getCode(), keyword) || contains(p.getName(), keyword)
                        || contains(p.getContactName(), keyword) || contains(p.getPhone(), keyword))
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public Partner getEntity(Long id) {
        return repository.findById(id).orElseThrow(() -> BizException.notFound("往来单位不存在"));
    }

    @Transactional
    public PartnerDto create(PartnerRequest request) {
        validate(request);
        String code = request.code().trim().toUpperCase();
        if (repository.existsByCode(code)) {
            throw BizException.conflict("单位编码 " + code + " 已存在");
        }
        Partner partner = new Partner();
        partner.setCode(code);
        apply(partner, request);
        repository.save(partner);
        auditService.log("基础资料", "CREATE_PARTNER", "PARTNER", partner.getId(), "新增往来单位 " + partner.getName());
        return toDto(partner);
    }

    @Transactional
    public PartnerDto update(Long id, PartnerRequest request) {
        validate(request);
        Partner partner = getEntity(id);
        String code = request.code().trim().toUpperCase();
        if (!partner.getCode().equals(code) && repository.existsByCode(code)) {
            throw BizException.conflict("单位编码 " + code + " 已存在");
        }
        partner.setCode(code);
        apply(partner, request);
        repository.save(partner);
        auditService.log("基础资料", "UPDATE_PARTNER", "PARTNER", id, "更新往来单位 " + partner.getName());
        return toDto(partner);
    }

    private void validate(PartnerRequest request) {
        if (!TYPES.contains(request.type())) {
            throw new BizException("往来单位类型不合法");
        }
        if (request.status() != null && !STATUSES.contains(request.status())) {
            throw new BizException("状态不合法");
        }
        if (request.settlementDays() < 0 || request.settlementDays() > 365) {
            throw new BizException("账期需在 0-365 天之间");
        }
    }

    private void apply(Partner partner, PartnerRequest request) {
        partner.setType(request.type());
        partner.setName(request.name().trim());
        partner.setShortName(request.shortName());
        partner.setContactName(request.contactName());
        partner.setPhone(request.phone());
        partner.setEmail(request.email());
        partner.setAddress(request.address());
        partner.setTaxNo(request.taxNo());
        partner.setCreditLimit(MoneyUtils.money(request.creditLimit()));
        partner.setSettlementDays(request.settlementDays());
        partner.setRating(StringUtils.hasText(request.rating()) ? request.rating() : "B");
        partner.setStatus(StringUtils.hasText(request.status()) ? request.status() : "ACTIVE");
        partner.setRemark(request.remark());
    }

    public PartnerDto toDto(Partner p) {
        return new PartnerDto(p.getId(), p.getType(), p.getCode(), p.getName(), p.getShortName(), p.getContactName(),
                p.getPhone(), p.getEmail(), p.getAddress(), p.getTaxNo(), p.getCreditLimit(), p.getSettlementDays(),
                p.getRating(), p.getStatus(), p.getRemark());
    }

    private boolean contains(String source, String keyword) {
        return source != null && source.toLowerCase().contains(keyword.toLowerCase());
    }

    public record PartnerRequest(@jakarta.validation.constraints.NotBlank(message = "请填写单位类型") String type,
                                 @jakarta.validation.constraints.NotBlank(message = "请填写单位编码") String code,
                                 @jakarta.validation.constraints.NotBlank(message = "请填写单位名称") String name,
                                 String shortName, String contactName, String phone, String email, String address,
                                 String taxNo, BigDecimal creditLimit, int settlementDays, String rating, String status,
                                 String remark) {
    }

    public record PartnerDto(Long id, String type, String code, String name, String shortName, String contactName,
                             String phone, String email, String address, String taxNo, BigDecimal creditLimit,
                             int settlementDays, String rating, String status, String remark) {
    }
}

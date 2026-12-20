package com.leen.erp.production;

import com.leen.erp.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "mfg_bom", uniqueConstraints = @UniqueConstraint(name = "uk_bom_code_version", columnNames = {"tenant_id", "code", "version"}))
public class Bom extends BaseEntity {
    @Column(nullable = false, length = 40)
    private String code;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(nullable = false, length = 16)
    private String version = "V1.0";

    @Column(nullable = false)
    private boolean active = true;

    @Column(length = 500)
    private String remark;
}

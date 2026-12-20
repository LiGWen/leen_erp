package com.leen.erp.masterdata;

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
@Table(name = "md_warehouse", uniqueConstraints = @UniqueConstraint(name = "uk_warehouse_code", columnNames = {"tenant_id", "code"}))
public class Warehouse extends BaseEntity {
    @Column(nullable = false, length = 32)
    private String code;

    @Column(nullable = false, length = 128)
    private String name;

    @Column(length = 255)
    private String location;

    @Column(length = 64)
    private String manager;

    @Column(length = 32)
    private String phone;

    @Column(name = "default_flag", nullable = false)
    private boolean defaultFlag = false;

    @Column(nullable = false, length = 16)
    private String status = "ACTIVE";

    @Column(length = 500)
    private String remark;
}

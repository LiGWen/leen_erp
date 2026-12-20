package com.leen.erp.masterdata;

import com.leen.erp.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@Entity
@Table(name = "md_partner", uniqueConstraints = @UniqueConstraint(name = "uk_partner_code", columnNames = {"tenant_id", "code"}))
public class Partner extends BaseEntity {
    /** CUSTOMER / SUPPLIER / BOTH */
    @Column(nullable = false, length = 16)
    private String type;

    @Column(nullable = false, length = 32)
    private String code;

    @Column(nullable = false, length = 128)
    private String name;

    @Column(name = "short_name", length = 64)
    private String shortName;

    @Column(name = "contact_name", length = 64)
    private String contactName;

    @Column(length = 32)
    private String phone;

    @Column(length = 128)
    private String email;

    @Column(length = 255)
    private String address;

    @Column(name = "tax_no", length = 64)
    private String taxNo;

    @Column(name = "credit_limit", nullable = false, precision = 18, scale = 2)
    private BigDecimal creditLimit = BigDecimal.ZERO;

    @Column(name = "settlement_days", nullable = false)
    private int settlementDays = 30;

    @Column(length = 8)
    private String rating = "B";

    @Column(nullable = false, length = 16)
    private String status = "ACTIVE";

    @Column(length = 500)
    private String remark;
}

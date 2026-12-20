package com.leen.erp.finance;

import com.leen.erp.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@Entity
@Table(name = "fin_receivable", indexes = {
        @Index(name = "idx_ar_customer", columnList = "customer_id"),
        @Index(name = "idx_ar_source", columnList = "source_type,source_id")
})
public class Receivable extends BaseEntity {
    @Column(name = "ar_no", nullable = false, length = 40)
    private String arNo;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "customer_name", nullable = false, length = 128)
    private String customerName;

    @Column(name = "source_type", nullable = false, length = 32)
    private String sourceType;

    @Column(name = "source_id")
    private Long sourceId;

    @Column(name = "source_no", length = 64)
    private String sourceNo;

    @Column(name = "invoice_date", nullable = false)
    private LocalDate invoiceDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(name = "paid_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal paidAmount = BigDecimal.ZERO;

    /** UNPAID / PARTIAL / PAID；逾期状态由到期日动态计算 */
    @Column(nullable = false, length = 16)
    private String status = "UNPAID";

    @Column(length = 500)
    private String remark;
}

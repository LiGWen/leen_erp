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
@Table(name = "fin_payment_record", indexes = {
        @Index(name = "idx_payment_date", columnList = "payment_date")
})
public class PaymentRecord extends BaseEntity {
    @Column(name = "payment_no", nullable = false, length = 40)
    private String paymentNo;

    /** RECEIPT 收款 / PAYMENT 付款 */
    @Column(nullable = false, length = 16)
    private String direction;

    /** CUSTOMER / SUPPLIER */
    @Column(name = "party_type", nullable = false, length = 16)
    private String partyType;

    @Column(name = "party_id", nullable = false)
    private Long partyId;

    @Column(name = "party_name", nullable = false, length = 128)
    private String partyName;

    @Column(name = "source_type", nullable = false, length = 16)
    private String sourceType;

    @Column(name = "source_id", nullable = false)
    private Long sourceId;

    @Column(name = "source_no", length = 40)
    private String sourceNo;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 16)
    private String method = "BANK";

    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;

    @Column(name = "reference_no", length = 64)
    private String referenceNo;

    @Column(length = 500)
    private String remark;
}

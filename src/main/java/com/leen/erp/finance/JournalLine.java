package com.leen.erp.finance;

import com.leen.erp.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@Entity
@Table(name = "fin_journal_line", indexes = @Index(name = "idx_journal_line_entry", columnList = "entry_id"))
public class JournalLine extends BaseEntity {
    @Column(name = "entry_id", nullable = false)
    private Long entryId;

    @Column(name = "account_code", nullable = false, length = 16)
    private String accountCode;

    @Column(name = "account_name", nullable = false, length = 64)
    private String accountName;

    @Column(length = 255)
    private String description;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal debit = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal credit = BigDecimal.ZERO;
}

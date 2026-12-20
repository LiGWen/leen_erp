package com.leen.erp.finance;

import com.leen.erp.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@Entity
@Table(name = "fin_journal_entry", indexes = {
        @Index(name = "idx_journal_date", columnList = "entry_date"),
        @Index(name = "idx_journal_source", columnList = "source_type,source_id")
})
public class JournalEntry extends BaseEntity {
    @Column(name = "entry_no", nullable = false, unique = true, length = 40)
    private String entryNo;

    @Column(name = "entry_date", nullable = false)
    private LocalDate entryDate;

    @Column(name = "source_type", nullable = false, length = 32)
    private String sourceType;

    @Column(name = "source_id")
    private Long sourceId;

    @Column(name = "source_no", length = 64)
    private String sourceNo;

    @Column(nullable = false, length = 500)
    private String description;
}

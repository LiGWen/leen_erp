package com.leen.erp.platform.sequence;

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
@Table(name = "sys_sequence", uniqueConstraints = @UniqueConstraint(name = "uk_sequence_key", columnNames = {"tenant_id", "seq_key"}))
public class DocSequence extends BaseEntity {
    @Column(name = "seq_key", nullable = false, length = 64)
    private String seqKey;

    @Column(name = "current_value", nullable = false)
    private long currentValue;
}

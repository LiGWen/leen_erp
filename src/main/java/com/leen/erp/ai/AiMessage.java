package com.leen.erp.ai;

import com.leen.erp.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "sys_ai_message", indexes = @Index(name = "idx_ai_msg_conv", columnList = "conversation_id"))
public class AiMessage extends BaseEntity {
    @Column(name = "conversation_id", nullable = false)
    private Long conversationId;

    /** user / assistant */
    @Column(nullable = false, length = 16)
    private String role;

    @Lob
    @Column(nullable = false)
    private String content;

    @Column(length = 64)
    private String provider;

    @Column(length = 16)
    private String mode;
}

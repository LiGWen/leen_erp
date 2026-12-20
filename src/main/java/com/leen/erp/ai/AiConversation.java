package com.leen.erp.ai;

import com.leen.erp.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "sys_ai_conversation", indexes = @Index(name = "idx_ai_conv_user", columnList = "user_id"))
public class AiConversation extends BaseEntity {
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = 128)
    private String title;

    @Column(name = "last_message_at")
    private LocalDateTime lastMessageAt;
}

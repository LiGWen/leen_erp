package com.leen.erp.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "leen.jwt")
public class JwtProperties {
    private String secret = "leen-erp-demo-secret-change-me-in-production-2026";
    private int expireHours = 24;
}

package com.leen.erp.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@ConfigurationProperties(prefix = "leen.app")
public class AppProperties {
    private String name = "Leen ERP";
    private String version = "1.0.1";
    private String company = "Leen ERP 团队";
    private String contactEmail = "leen_wh@163.com";
    private List<String> corsAllowedOrigins = new ArrayList<>(List.of("http://localhost:5173", "http://127.0.0.1:5173", "http://localhost:4173"));
}

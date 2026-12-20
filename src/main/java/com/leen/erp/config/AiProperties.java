package com.leen.erp.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "leen.ai")
public class AiProperties {
    private String apiKey = "";
    private String baseUrl = "https://api.deepseek.com";
    private String model = "deepseek-chat";
    private double temperature = 0.4;
    private int maxTokens = 1200;
    private int timeoutSeconds = 45;
    private int leadTimeDays = 7;
    private int coverDays = 14;
}

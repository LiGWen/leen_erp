package com.leen.erp.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.leen.erp.config.AiProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 兼容协议网关（DeepSeek、通义千问、Kimi、OpenAI、Ollama 等均可接入）。
 * 未配置 API Key 时 isOnline() 为 false，由上层自动降级到本地确定性智能引擎。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiGateway {
    private final AiProperties properties;
    private final ObjectMapper objectMapper;

    public boolean isOnline() {
        return StringUtils.hasText(properties.getApiKey());
    }

    public String providerLabel() {
        return isOnline() ? properties.getModel() : "Leen 智能引擎";
    }

    public String mode() {
        return isOnline() ? "CLOUD" : "LOCAL";
    }

    public String chat(String systemPrompt, String userPrompt) {
        if (!isOnline()) {
            throw new AiProviderException("未配置 AI API Key");
        }
        try {
            String url = properties.getBaseUrl().replaceAll("/+$", "") + "/chat/completions";
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", properties.getModel());
            body.put("temperature", properties.getTemperature());
            body.put("max_tokens", properties.getMaxTokens());
            body.put("stream", false);
            List<Map<String, String>> messages = new ArrayList<>();
            messages.add(Map.of("role", "system", "content", systemPrompt));
            messages.add(Map.of("role", "user", "content", userPrompt));
            body.put("messages", messages);
            String payload = objectMapper.writeValueAsString(body);
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(Math.max(10, properties.getTimeoutSeconds())))
                    .header("Authorization", "Bearer " + properties.getApiKey())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new AiProviderException("大模型服务返回异常状态 " + response.statusCode() + "：" + abbreviate(response.body(), 240));
            }
            JsonNode root = objectMapper.readTree(response.body());
            JsonNode contentNode = root.path("choices").path(0).path("message").path("content");
            String content = contentNode.asText("");
            if (!StringUtils.hasText(content)) {
                throw new AiProviderException("大模型返回内容为空");
            }
            return content.trim();
        } catch (AiProviderException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("AI provider call failed: {}", ex.getMessage());
            throw new AiProviderException("调用大模型失败：" + ex.getMessage());
        }
    }

    private String abbreviate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max) + "...";
    }

    public static class AiProviderException extends RuntimeException {
        public AiProviderException(String message) {
            super(message);
        }
    }
}

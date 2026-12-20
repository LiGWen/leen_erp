package com.leen.erp.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leen.erp.common.BizException;
import com.leen.erp.config.AiProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('ai:use')")
public class AiController {
    private final AiAssistantService assistantService;
    private final AiInsightService insightService;
    private final ForecastService forecastService;
    private final AiDraftService draftService;
    private final AiGateway aiGateway;
    private final AiProperties aiProperties;
    private final ObjectMapper objectMapper;
    private final ExecutorService aiExecutor;

    @GetMapping("/status")
    public AiStatus status() {
        return new AiStatus(aiGateway.mode(), aiGateway.providerLabel(), aiGateway.isOnline() ? aiProperties.getModel() : "leen-insight-engine",
                aiGateway.isOnline(),
                List.of("经营问答", "智能洞察", "AI 文书", "销售预测", "智能补货"),
                List.of("本月销售怎么样？", "有哪些库存风险？", "应收逾期集中在哪些客户？", "预测未来 3 个月销售收入", "帮我写一封催款函"));
    }

    @GetMapping("/conversations")
    public List<AiAssistantService.ConversationView> conversations(Authentication authentication) {
        return assistantService.conversations(authentication.getName());
    }

    @GetMapping("/conversations/{id}/messages")
    public List<AiAssistantService.MessageView> messages(@PathVariable Long id, Authentication authentication) {
        return assistantService.messages(authentication.getName(), id);
    }

    @DeleteMapping("/conversations/{id}")
    public void deleteConversation(@PathVariable Long id, Authentication authentication) {
        assistantService.deleteConversation(authentication.getName(), id);
    }

    @GetMapping("/insights")
    public List<AiInsightService.AiInsight> insights() {
        return insightService.insights();
    }

    @GetMapping("/forecast/sales")
    public ForecastService.SalesForecast salesForecast() {
        return forecastService.salesForecast();
    }

    @GetMapping("/replenishment")
    public ForecastService.ReplenishmentPlan replenishment() {
        return forecastService.replenishment();
    }

    @GetMapping("/drafts/options")
    public AiDraftService.DraftOptions draftOptions() {
        return draftService.draftOptions();
    }

    @PostMapping("/drafts")
    public AiDraftService.DraftResult draft(@Valid @RequestBody DraftRequest request) {
        return draftService.generate(request.type(), request.targetId(), request.tone());
    }

    @PostMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chat(@Valid @RequestBody ChatRequest request, Authentication authentication) {
        SseEmitter emitter = new SseEmitter(180_000L);
        String username = authentication.getName();
        aiExecutor.execute(() -> {
            try {
                AiAssistantService.ChatResult result = assistantService.chat(username, request.conversationId(), request.message());
                Map<String, Object> meta = new LinkedHashMap<>();
                meta.put("conversationId", result.conversationId());
                meta.put("title", result.title());
                meta.put("provider", result.provider());
                meta.put("mode", result.mode());
                emitter.send(SseEmitter.event().name("meta").data(toJson(meta)));
                streamContent(emitter, result.content());
                Map<String, Object> done = new LinkedHashMap<>();
                done.put("messageId", result.messageId());
                done.put("provider", result.provider());
                done.put("mode", result.mode());
                done.put("suggestions", result.suggestions());
                emitter.send(SseEmitter.event().name("done").data(toJson(done)));
                emitter.complete();
            } catch (Exception ex) {
                try {
                    String message = ex instanceof BizException ? ex.getMessage() : "AI 助手暂时无法回答，请稍后重试";
                    emitter.send(SseEmitter.event().name("error").data(toJson(Map.of("message", message))));
                    emitter.complete();
                } catch (Exception ignored) {
                    emitter.completeWithError(ex);
                }
            }
        });
        return emitter;
    }

    private void streamContent(SseEmitter emitter, String content) throws IOException, InterruptedException {
        int length = content.length();
        int index = 0;
        while (index < length) {
            int codePoints = Math.min(14, content.codePointCount(index, length));
            int end = content.offsetByCodePoints(index, codePoints);
            String chunk = content.substring(index, end);
            try {
                emitter.send(SseEmitter.event().name("delta").data(toJson(Map.of("content", chunk))));
            } catch (IOException | IllegalStateException ex) {
                return;
            }
            index = end;
            if (index < length) {
                Thread.sleep(14);
            }
        }
    }

    private String toJson(Map<String, Object> value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return "{}";
        }
    }

    public record ChatRequest(Long conversationId,
                              @NotBlank(message = "请输入问题") @Size(max = 1000, message = "问题最多 1000 字") String message) {
    }

    public record DraftRequest(@NotBlank(message = "请选择文书类型") String type, Long targetId, String tone) {
    }

    public record AiStatus(String mode, String provider, String model, boolean online, List<String> features, List<String> suggestions) {
    }
}

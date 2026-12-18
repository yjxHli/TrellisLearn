package com.trellislearn.ai.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 兼容协议适配器（spec 8.12.10 / T021）。
 * 仅由后端发起请求；API Key 只放入 Authorization 头，不进入日志、响应或异常消息；不跟随重定向。
 */
@Component
public class OpenAiCompatibleAdapter {

    public record ChatMessage(String role, String text, String imageDataUrl) {
    }

    public record ProviderResult(
            boolean success,
            String failureCategory,
            String content,
            Long inputTokens,
            Long outputTokens,
            Long totalTokens,
            String providerRequestId,
            boolean streamObserved,
            int httpStatus) {

        public boolean hasUsage() {
            return inputTokens != null || outputTokens != null || totalTokens != null;
        }
    }

    private final ObjectMapper objectMapper;
    private final AiProperties properties;
    private final HttpClient httpClient;

    public OpenAiCompatibleAdapter(ObjectMapper objectMapper, AiProperties properties) {
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout() == null ? Duration.ofSeconds(5) : properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public ProviderResult chat(String baseUrl, String apiKey, String modelId, List<ChatMessage> messages,
                               int maxTokens, boolean stream) {
        try {
            URI uri = resolveChatUri(baseUrl);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("model", modelId);
            payload.put("stream", stream);
            payload.put("max_tokens", maxTokens);
            payload.put("messages", toMessages(messages));
            String body = objectMapper.writeValueAsString(payload);

            HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                    .header("Content-Type", "application/json")
                    .timeout(properties.requestTimeout() == null ? Duration.ofSeconds(30) : properties.requestTimeout())
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
            if (apiKey != null && !apiKey.isBlank()) {
                builder.header("Authorization", "Bearer " + apiKey);
            }
            HttpResponse<String> response = httpClient.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = response.statusCode();
            String responseBody = response.body() == null ? "" : response.body();
            if (status >= 200 && status < 300) {
                if (stream) {
                    boolean observed = responseBody.contains("data:") || responseBody.contains("[DONE]");
                    return new ProviderResult(true, null, responseBody, null, null, null, null, observed, status);
                }
                return parseSuccess(responseBody, status);
            }
            return new ProviderResult(false, classifyStatus(status), null, null, null, null, null, false, status);
        } catch (HttpTimeoutException ex) {
            return new ProviderResult(false, "timeout", null, null, null, null, null, false, 0);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new ProviderResult(false, "connection_interrupted", null, null, null, null, null, false, 0);
        } catch (IllegalArgumentException ex) {
            return new ProviderResult(false, "invalid_endpoint", null, null, null, null, null, false, 0);
        } catch (Exception ex) {
            return new ProviderResult(false, "connection_error", null, null, null, null, null, false, 0);
        }
    }

    private URI resolveChatUri(String baseUrl) {
        String trimmed = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        if (trimmed.endsWith("/chat/completions")) {
            return URI.create(trimmed);
        }
        return URI.create(trimmed + "/chat/completions");
    }

    private List<Map<String, Object>> toMessages(List<ChatMessage> messages) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ChatMessage message : messages) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("role", message.role());
            if (message.imageDataUrl() != null) {
                map.put("content", List.of(
                        Map.of("type", "text", "text", message.text() == null ? "" : message.text()),
                        Map.of("type", "image_url", "image_url", Map.of("url", message.imageDataUrl()))));
            } else {
                map.put("content", message.text() == null ? "" : message.text());
            }
            result.add(map);
        }
        return result;
    }

    private ProviderResult parseSuccess(String responseBody, int status) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode choices = root.path("choices");
            String content = "";
            if (choices.isArray() && !choices.isEmpty()) {
                content = choices.get(0).path("message").path("content").asText("");
            }
            JsonNode usage = root.path("usage");
            Long inputTokens = null;
            Long outputTokens = null;
            Long totalTokens = null;
            if (usage.hasNonNull("prompt_tokens")) {
                inputTokens = usage.get("prompt_tokens").asLong();
            }
            if (usage.hasNonNull("completion_tokens")) {
                outputTokens = usage.get("completion_tokens").asLong();
            }
            if (usage.hasNonNull("total_tokens")) {
                totalTokens = usage.get("total_tokens").asLong();
            } else if (inputTokens != null && outputTokens != null) {
                totalTokens = inputTokens + outputTokens;
            }
            String providerRequestId = root.path("id").isTextual() ? root.get("id").asText() : null;
            return new ProviderResult(true, null, content, inputTokens, outputTokens, totalTokens,
                    providerRequestId, false, status);
        } catch (Exception ex) {
            return new ProviderResult(false, "unparseable_response", null, null, null, null, null, false, status);
        }
    }

    private String classifyStatus(int status) {
        if (status >= 300 && status < 400) {
            return "insecure_redirect";
        }
        if (status == 401 || status == 403) {
            return "auth_failed";
        }
        if (status == 404) {
            return "model_not_found";
        }
        if (status == 408 || status == 504) {
            return "timeout";
        }
        if (status == 429) {
            return "rate_limited";
        }
        if (status == 400 || status == 422) {
            return "incompatible";
        }
        if (status >= 500) {
            return "server_error";
        }
        return "http_error";
    }

    public static String imageDataUrl(byte[] bytes, String mimeType) {
        return "data:" + mimeType + ";base64," + Base64.getEncoder().encodeToString(bytes);
    }
}

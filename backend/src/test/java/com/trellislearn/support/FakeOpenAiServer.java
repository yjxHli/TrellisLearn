package com.trellislearn.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 测试用 OpenAI 兼容假服务：只监听本机回环地址，用于验证连接/能力测试、调用、失败与超时分类，不访问外部网络。
 */
public final class FakeOpenAiServer implements AutoCloseable {

    public enum Mode {
        SUCCESS_WITH_USAGE,
        SUCCESS_NO_USAGE,
        SUCCESS_INVALID_EXTRACTION_JSON,
        ERROR_401,
        ERROR_500,
        ERROR_429,
        TIMEOUT
    }

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String DEFAULT_EXTRACTION_CONTENT =
            "{\"entryTitle\":\"测试条目\",\"points\":[{\"title\":\"知识点1\",\"content\":\"内容1\"}]}";
    private static final String VISION_EXTRACTION_CONTENT =
            "{\"entryTitle\":\"图片条目\",\"points\":[{\"title\":\"图像知识点\",\"content\":\"图像内容\"}]}";

    private final HttpServer server;
    private final AtomicReference<Mode> mode = new AtomicReference<>(Mode.SUCCESS_WITH_USAGE);
    private final AtomicReference<String> customExtractionContent = new AtomicReference<>();
    private final AtomicInteger requestCount = new AtomicInteger();
    private final List<String> requestBodies = Collections.synchronizedList(new ArrayList<>());
    private final List<String> authorizations = Collections.synchronizedList(new ArrayList<>());

    public FakeOpenAiServer() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.createContext("/v1/chat/completions", this::handle);
        server.start();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
    }

    public void setMode(Mode mode) {
        this.mode.set(mode);
    }

    public int requestCount() {
        return requestCount.get();
    }

    public String lastRequestBody() {
        synchronized (requestBodies) {
            return requestBodies.isEmpty() ? null : requestBodies.get(requestBodies.size() - 1);
        }
    }

    public String lastAuthorization() {
        synchronized (authorizations) {
            return authorizations.isEmpty() ? null : authorizations.get(authorizations.size() - 1);
        }
    }

    public void setExtractionContent(String content) {
        customExtractionContent.set(content);
    }

    public void reset() {
        requestCount.set(0);
        requestBodies.clear();
        authorizations.clear();
        mode.set(Mode.SUCCESS_WITH_USAGE);
        customExtractionContent.set(null);
    }

    private void handle(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        synchronized (requestBodies) {
            requestBodies.add(body);
        }
        authorizations.add(exchange.getRequestHeaders().getFirst("Authorization"));
        requestCount.incrementAndGet();
        Mode current = mode.get();
        if (current == Mode.TIMEOUT) {
            try {
                Thread.sleep(3000);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            respond(exchange, 200, successBody(false, false), "application/json");
            return;
        }
        if (current == Mode.ERROR_401) {
            respond(exchange, 401, "{\"error\":{\"message\":\"invalid api key\"}}", "application/json");
            return;
        }
        if (current == Mode.ERROR_500) {
            respond(exchange, 500, "{\"error\":{\"message\":\"server error\"}}", "application/json");
            return;
        }
        if (current == Mode.ERROR_429) {
            respond(exchange, 429, "{\"error\":{\"message\":\"rate limited\"}}", "application/json");
            return;
        }
        boolean stream = body.contains("\"stream\":true");
        if (stream) {
            respond(exchange, 200, "data: {\"choices\":[{\"delta\":{\"content\":\"ok\"}}]}\n\ndata: [DONE]\n",
                    "text/event-stream");
            return;
        }
        if (current == Mode.SUCCESS_NO_USAGE) {
            respond(exchange, 200, successBody(false, false), "application/json");
            return;
        }
        if (current == Mode.SUCCESS_INVALID_EXTRACTION_JSON) {
            respond(exchange, 200, "{\"id\":\"chatcmpl-bad\",\"choices\":[{\"message\":{\"content\":\"not-json\"}}],"
                    + "\"usage\":{\"prompt_tokens\":5,\"completion_tokens\":5,\"total_tokens\":10}}", "application/json");
            return;
        }
        boolean vision = body.contains("\"image_url\"");
        respond(exchange, 200, successBody(true, vision), "application/json");
    }

    private String successBody(boolean withUsage, boolean vision) {
        String custom = customExtractionContent.get();
        String content = custom != null ? custom : (vision ? VISION_EXTRACTION_CONTENT : DEFAULT_EXTRACTION_CONTENT);
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "assistant");
        message.put("content", content);
        Map<String, Object> choice = new LinkedHashMap<>();
        choice.put("message", message);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", "chatcmpl-test-" + requestCount.get());
        body.put("choices", List.of(choice));
        if (withUsage) {
            Map<String, Object> usage = new LinkedHashMap<>();
            usage.put("prompt_tokens", 10);
            usage.put("completion_tokens", 20);
            usage.put("total_tokens", 30);
            body.put("usage", usage);
        }
        try {
            return JSON.writeValueAsString(body);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void respond(HttpExchange exchange, int status, String body, String contentType) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}

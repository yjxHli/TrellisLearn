package com.trellislearn.common.error;

import com.trellislearn.common.web.TraceIdFilter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T005：统一 API 错误响应、traceId、异常映射与未知异常脱敏基线。
 */
class ApiErrorHandlingTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new TestController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new TraceIdFilter())
                .build();
    }

    @Test
    void malformedRequestReturns400WithTraceId() throws Exception {
        mockMvc.perform(get("/test/probe/param"))
                .andExpect(status().isBadRequest())
                .andExpect(header().exists(TraceIdFilter.TRACE_ID_HEADER))
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    @Test
    void unauthenticatedReturns401() throws Exception {
        mockMvc.perform(get("/test/probe/auth"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void notFoundReturns404() throws Exception {
        mockMvc.perform(get("/test/probe/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void conflictReturns409() throws Exception {
        mockMvc.perform(get("/test/probe/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    void beanValidationFailureReturns422WithFieldDetails() throws Exception {
        mockMvc.perform(post("/test/probe/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("name"));
    }

    @Test
    void unknownExceptionReturns500WithoutStackSqlOrSecrets() throws Exception {
        mockMvc.perform(get("/test/probe/unknown")
                        .header(TraceIdFilter.TRACE_ID_HEADER, "trace-abc-12345"))
                .andExpect(status().isInternalServerError())
                .andExpect(header().string(TraceIdFilter.TRACE_ID_HEADER, "trace-abc-12345"))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("服务器内部错误"))
                .andExpect(jsonPath("$.traceId").value("trace-abc-12345"))
                .andExpect(jsonPath("$.details").doesNotExist())
                .andExpect(content().string(not(containsString("SQL"))))
                .andExpect(content().string(not(containsString("secret"))))
                .andExpect(content().string(not(containsString("sk-"))))
                .andExpect(content().string(not(containsString("RuntimeException"))));
    }

    @RestController
    static class TestController {

        @GetMapping("/test/probe/param")
        String param(@RequestParam("required") String required) {
            return required;
        }

        @GetMapping("/test/probe/auth")
        String auth() {
            throw new UnauthenticatedException();
        }

        @GetMapping("/test/probe/missing")
        String missing() {
            throw new ResourceNotFoundException("资源不存在");
        }

        @GetMapping("/test/probe/conflict")
        String conflict() {
            throw new ConflictException("状态冲突");
        }

        @PostMapping("/test/probe/validate")
        String validate(@Valid @RequestBody Payload payload) {
            return payload.name();
        }

        @GetMapping("/test/probe/unknown")
        String unknown() {
            throw new RuntimeException("SQL select secret from t; apiKey=sk-12345678abcd");
        }
    }

    record Payload(@NotBlank(message = "名称不能为空") String name) {
    }
}

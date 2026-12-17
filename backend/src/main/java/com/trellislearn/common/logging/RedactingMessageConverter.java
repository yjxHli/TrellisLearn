package com.trellislearn.common.logging;

import ch.qos.logback.classic.pattern.MessageConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

/**
 * Logback 消息脱敏转换器（logback-spring.xml 中的 %redact）。
 */
public class RedactingMessageConverter extends MessageConverter {

    @Override
    public String convert(ILoggingEvent event) {
        return SensitiveDataRedactor.redact(super.convert(event));
    }
}

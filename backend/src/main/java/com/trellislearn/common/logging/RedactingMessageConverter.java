package com.trellislearn.common.logging;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.pattern.CompositeConverter;

/**
 * Logback 消息脱敏转换器（logback-spring.xml 中的 %redact(%msg)）。
 */
public class RedactingMessageConverter extends CompositeConverter<ILoggingEvent> {

    @Override
    protected String transform(ILoggingEvent event, String in) {
        return SensitiveDataRedactor.redact(in);
    }
}

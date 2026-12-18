package com.trellislearn.identity.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 凭据域加密配置：密钥只从环境/安全配置注入，不写入代码或日志。
 */
@ConfigurationProperties(prefix = "trellis.security")
public record SecurityProperties(String credentialKeyBase64) {
}

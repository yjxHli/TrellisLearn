package com.trellislearn.identity.interfaces;

import com.trellislearn.identity.application.AuthProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * 解析请求是否来自公网/跨不可信网络（AC-187）。解析失败按不可信处理（fail closed）。
 */
@Component
public class AccessBoundaryResolver {

    private final AuthProperties properties;

    public AccessBoundaryResolver(AuthProperties properties) {
        this.properties = properties;
    }

    public boolean isUntrusted(HttpServletRequest request) {
        if (properties.publicBoundary()) {
            return true;
        }
        String remoteAddress = request.getRemoteAddr();
        if (remoteAddress == null || remoteAddress.isBlank()) {
            return true;
        }
        try {
            InetAddress address = InetAddress.getByName(remoteAddress);
            return !(address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress());
        } catch (UnknownHostException ex) {
            return true;
        }
    }
}

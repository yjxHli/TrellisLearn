package com.trellislearn.ai.domain;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Set;

/**
 * 模型 API 地址安全校验（spec 8.12.1 SYS-01 / AC-131）。
 * 默认 HTTPS；本机/局域网 HTTP 仅在显式授权时允许；拒绝云元数据、链路本地、嵌入式凭据与危险协议。
 */
public final class ModelUrlValidator {

    private static final Set<String> BLOCKED_HOSTS = Set.of(
            "metadata.google.internal", "metadata", "instance-data");
    private static final String[] BLOCKED_IPS = {"169.254.169.254", "100.100.100.200", "fd00:ec2::254"};

    private ModelUrlValidator() {
    }

    public static void validate(String baseUrl, boolean allowInsecureLocal) {
        URI uri;
        try {
            uri = URI.create(baseUrl == null ? "" : baseUrl.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("模型 API 地址格式非法");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new IllegalArgumentException("模型 API 地址仅允许 http/https 协议");
        }
        if (uri.getRawUserInfo() != null) {
            throw new IllegalArgumentException("模型 API 地址不得包含嵌入式凭据");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("模型 API 地址缺少主机名");
        }
        String normalizedHost = host.toLowerCase(Locale.ROOT);
        if (BLOCKED_HOSTS.contains(normalizedHost)) {
            throw new IllegalArgumentException("拒绝云元数据或内部元数据端点");
        }
        InetAddress address = resolveLiteral(normalizedHost);
        if (address != null) {
            if (address.isLinkLocalAddress() || address.isAnyLocalAddress() || address.isMulticastAddress()) {
                throw new IllegalArgumentException("拒绝链路本地、未指定或组播地址");
            }
            for (String blocked : BLOCKED_IPS) {
                if (address.getHostAddress().equalsIgnoreCase(blocked)) {
                    throw new IllegalArgumentException("拒绝云元数据端点");
                }
            }
        }
        boolean localTarget = normalizedHost.equals("localhost")
                || (address != null && (address.isLoopbackAddress() || address.isSiteLocalAddress()));
        if (scheme.equals("http")) {
            if (!allowInsecureLocal || !localTarget) {
                throw new IllegalArgumentException("模型 API 地址默认要求 HTTPS；本机/局域网 HTTP 需显式授权");
            }
        }
        if (uri.getPath() != null && uri.getPath().contains("..")) {
            throw new IllegalArgumentException("模型 API 地址路径非法");
        }
    }

    private static InetAddress resolveLiteral(String host) {
        if (!host.matches("[0-9.]+") && !host.contains(":")) {
            return null;
        }
        try {
            return InetAddress.getByName(host);
        } catch (UnknownHostException ex) {
            return null;
        }
    }
}

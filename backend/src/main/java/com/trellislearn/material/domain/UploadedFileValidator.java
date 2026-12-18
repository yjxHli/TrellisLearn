package com.trellislearn.material.domain;

import com.trellislearn.common.error.ApiException;
import com.trellislearn.common.error.ErrorCode;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;

/**
 * 上传文件服务端校验（REQ-90/91，SCN-01）：仅 PNG 与 Markdown，校验扩展名、MIME、签名、内容、大小与像素。
 */
public final class UploadedFileValidator {

    public enum Kind {
        PNG, MARKDOWN
    }

    public record ValidatedFile(Kind kind, String mimeType, String extension, String originalName,
                                byte[] content, int width, int height, String checksumSha256) {
    }

    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
    private static final Set<String> MD_MIME_TYPES = Set.of("text/markdown", "text/x-markdown", "text/plain");

    private UploadedFileValidator() {
    }

    public static ValidatedFile validate(String filename, String declaredContentType, byte[] content,
                                         long maxPngBytes, long maxMdBytes, long maxPngPixels) {
        String safeName = sanitizeFilename(filename);
        String lower = safeName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) {
            return validatePng(safeName, declaredContentType, content, maxPngBytes, maxPngPixels);
        }
        if (lower.endsWith(".md")) {
            return validateMarkdown(safeName, declaredContentType, content, maxMdBytes);
        }
        throw new ApiException(ErrorCode.UNSUPPORTED_MEDIA_TYPE, "仅支持 PNG 图片（.png）与 Markdown（.md）文件");
    }

    private static ValidatedFile validatePng(String name, String declared, byte[] content, long maxBytes,
                                             long maxPixels) {
        String mime = normalizeMime(declared);
        if (mime != null && !mime.equals("image/png")) {
            throw new ApiException(ErrorCode.UNSUPPORTED_MEDIA_TYPE, "PNG 文件的 MIME 类型与实际内容不一致");
        }
        if (content.length > maxBytes) {
            throw new ApiException(ErrorCode.PAYLOAD_TOO_LARGE, "PNG 文件超过大小上限");
        }
        if (content.length < 33 || !startsWithPngSignature(content)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "文件内容不是有效的 PNG 图片");
        }
        if (!(content[12] == 'I' && content[13] == 'H' && content[14] == 'D' && content[15] == 'R')) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "PNG 图片缺少有效 IHDR 头");
        }
        int width = ByteBuffer.wrap(content, 16, 4).getInt();
        int height = ByteBuffer.wrap(content, 20, 4).getInt();
        if (width <= 0 || height <= 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "PNG 图片尺寸非法");
        }
        if ((long) width * height > maxPixels) {
            throw new ApiException(ErrorCode.PAYLOAD_TOO_LARGE, "PNG 图片像素数超过上限");
        }
        return new ValidatedFile(Kind.PNG, "image/png", ".png", name, content, width, height,
                sha256Hex(content));
    }

    private static ValidatedFile validateMarkdown(String name, String declared, byte[] content, long maxBytes) {
        String mime = normalizeMime(declared);
        if (mime != null && !MD_MIME_TYPES.contains(mime)) {
            throw new ApiException(ErrorCode.UNSUPPORTED_MEDIA_TYPE, "Markdown 文件的 MIME 类型与实际内容不一致");
        }
        if (content.length > maxBytes) {
            throw new ApiException(ErrorCode.PAYLOAD_TOO_LARGE, "Markdown 文件超过大小上限");
        }
        if (startsWithPngSignature(content)) {
            throw new ApiException(ErrorCode.UNSUPPORTED_MEDIA_TYPE, "Markdown 文件内容与声明的 Markdown 类型不一致");
        }
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(content))
                    .toString();
        } catch (CharacterCodingException ex) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Markdown 文件不是有效的 UTF-8 文本");
        }
        if (text.indexOf('\0') >= 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Markdown 文件包含非法二进制内容");
        }
        if (text.trim().isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "文件内容为空，无法分析");
        }
        return new ValidatedFile(Kind.MARKDOWN, "text/markdown", ".md", name, content, 0, 0, sha256Hex(content));
    }

    private static String sanitizeFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "文件名不能为空");
        }
        String normalized = filename.replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        String base = slash >= 0 ? normalized.substring(slash + 1) : normalized;
        base = base.trim();
        if (base.isEmpty() || base.length() > 512) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "文件名非法或过长");
        }
        return base;
    }

    private static String normalizeMime(String mime) {
        if (mime == null || mime.isBlank()) {
            return null;
        }
        int semicolon = mime.indexOf(';');
        return (semicolon >= 0 ? mime.substring(0, semicolon) : mime).trim().toLowerCase(Locale.ROOT);
    }

    private static boolean startsWithPngSignature(byte[] content) {
        if (content.length < PNG_SIGNATURE.length) {
            return false;
        }
        for (int i = 0; i < PNG_SIGNATURE.length; i++) {
            if (content[i] != PNG_SIGNATURE[i]) {
                return false;
            }
        }
        return true;
    }

    public static String sha256Hex(byte[] content) {
        return HexFormat.of().formatHex(sha256Bytes(content));
    }

    public static byte[] sha256Bytes(byte[] content) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(content);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}

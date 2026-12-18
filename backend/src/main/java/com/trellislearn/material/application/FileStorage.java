package com.trellislearn.material.application;

import com.trellislearn.common.error.ApiException;
import com.trellislearn.common.error.ErrorCode;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 原始文件与解析产物的本地受控存储（plan.md 3.5）：仅使用相对路径，防止路径穿越。
 */
@Component
public class FileStorage {

    private final Path root;

    public FileStorage(MaterialProperties properties) {
        this.root = Paths.get(properties.storage().root()).toAbsolutePath().normalize();
    }

    public String store(String category, String fileName, byte[] content) {
        try {
            Path target = root.resolve(category).resolve(fileName).normalize();
            if (!target.startsWith(root)) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "非法的存储路径");
            }
            Files.createDirectories(target.getParent());
            Files.write(target, content);
            return root.relativize(target).toString().replace('\\', '/');
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "文件持久化失败");
        }
    }

    public byte[] read(String relativePath) {
        try {
            Path target = root.resolve(relativePath).normalize();
            if (!target.startsWith(root) || !Files.isRegularFile(target)) {
                throw new ApiException(ErrorCode.NOT_FOUND, "原始文件不存在或已被删除");
            }
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "文件读取失败");
        }
    }

    public Path root() {
        return root;
    }
}

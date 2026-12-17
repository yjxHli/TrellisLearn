package com.trellislearn.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T002：验证 Plan 3.3 的模块目录与依赖方向约束。
 * 规则：domain 层不依赖 Spring Web/MyBatis/JDBC/HTTP；跨模块仅允许依赖他域 application 包。
 */
class ModuleDependencyTest {

    private static final Path MODULE_ROOT = Path.of("src/main/java/com/trellislearn");
    private static final Set<String> MODULES = Set.of(
            "common", "identity", "workspace", "material", "knowledge", "assessment",
            "planning", "analytics", "ai", "systemconfig", "governance");
    private static final List<String> DOMAIN_FORBIDDEN_IMPORTS = List.of(
            "import org.springframework.web",
            "import org.springframework.http",
            "import org.apache.ibatis",
            "import org.springframework.jdbc",
            "import java.sql",
            "import javax.sql",
            "import jakarta.servlet",
            "import org.springframework.web.client");

    @Test
    void moduleDirectoriesMatchPlan33() throws IOException {
        try (Stream<Path> dirs = Files.list(MODULE_ROOT)) {
            Set<String> actual = dirs.filter(Files::isDirectory)
                    .map(path -> path.getFileName().toString())
                    .collect(java.util.stream.Collectors.toSet());
            assertTrue(actual.containsAll(MODULES), "缺少 Plan 3.3 定义的模块目录: " + MODULES);
        }
    }

    @Test
    void everyModuleHasPackageDeclaration() throws IOException {
        for (String module : MODULES) {
            Path packageInfo = MODULE_ROOT.resolve(module).resolve("package-info.java");
            assertTrue(Files.isRegularFile(packageInfo), "缺少模块包声明: " + packageInfo);
            String source = Files.readString(packageInfo, StandardCharsets.UTF_8);
            assertTrue(source.contains("package com.trellislearn." + module + ";"),
                    "模块包声明不匹配: " + packageInfo);
        }
    }

    @Test
    void domainLayerDoesNotDependOnWebMyBatisJdbcOrHttp() throws IOException {
        for (String module : MODULES) {
            Path domainDir = MODULE_ROOT.resolve(module).resolve("domain");
            if (!Files.isDirectory(domainDir)) {
                continue;
            }
            for (Path sourceFile : javaFiles(domainDir)) {
                String source = Files.readString(sourceFile, StandardCharsets.UTF_8);
                for (String forbidden : DOMAIN_FORBIDDEN_IMPORTS) {
                    assertFalse(source.contains(forbidden),
                            "domain 层不允许依赖 " + forbidden + "，来源文件: " + sourceFile);
                }
            }
        }
    }

    @Test
    void crossModuleImportsOnlyReachApplicationLayer() throws IOException {
        for (String module : MODULES) {
            for (Path sourceFile : javaFiles(MODULE_ROOT.resolve(module))) {
                String source = Files.readString(sourceFile, StandardCharsets.UTF_8);
                for (String line : source.split("\\R")) {
                    String trimmed = line.trim();
                    if (!trimmed.startsWith("import com.trellislearn.")) {
                        continue;
                    }
                    String imported = trimmed.substring("import ".length()).replace(";", "").trim();
                    String[] parts = imported.split("\\.");
                    if (parts.length < 4) {
                        continue;
                    }
                    String targetModule = parts[2];
                    if (!MODULES.contains(targetModule) || targetModule.equals(module)
                            || targetModule.equals("common")) {
                        continue;
                    }
                    String targetLayer = parts[3];
                    assertTrue("application".equals(targetLayer) || "interfaces".equals(targetLayer),
                            "模块 " + module + " 跨模块依赖 " + imported
                                    + " 必须通过 application 公开接口（interfaces DTO 仅限契约），来源文件: " + sourceFile);
                }
            }
        }
    }

    private List<Path> javaFiles(Path root) throws IOException {
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.walk(root)) {
            return stream.filter(path -> path.toString().endsWith(".java")).toList();
        }
    }
}

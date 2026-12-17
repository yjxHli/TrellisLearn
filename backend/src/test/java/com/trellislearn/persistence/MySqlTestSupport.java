package com.trellislearn.persistence;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * T013 通用持久化测试基座（真实 MySQL 8.0.43，禁止 H2）。
 * 配置优先级：
 * 1) 环境变量 TRELLIS_TEST_MYSQL_URL / TRELLIS_TEST_MYSQL_USERNAME / TRELLIS_TEST_MYSQL_PASSWORD 指向真实 MySQL 8.0.43 实例；
 * 2) 未提供时通过 Testcontainers 启动 mysql:8.0.43 容器（需要可用 Docker 引擎）。
 */
public final class MySqlTestSupport {

    public static final String REQUIRED_MYSQL_VERSION = "8.0.43";

    private static volatile ConnectionInfo connectionInfo;

    private MySqlTestSupport() {
    }

    public record ConnectionInfo(String jdbcUrl, String username, String password, String source) {
    }

    public static synchronized ConnectionInfo connectionInfo() {
        if (connectionInfo == null) {
            String url = System.getenv("TRELLIS_TEST_MYSQL_URL");
            if (url != null && !url.isBlank()) {
                String username = System.getenv("TRELLIS_TEST_MYSQL_USERNAME");
                String password = System.getenv("TRELLIS_TEST_MYSQL_PASSWORD");
                if (username == null || username.isBlank()) {
                    throw new IllegalStateException("TRELLIS_TEST_MYSQL_USERNAME 未配置，无法连接真实 MySQL 测试实例");
                }
                connectionInfo = new ConnectionInfo(url, username, password == null ? "" : password, "external-mysql-8.0.43");
            } else {
                connectionInfo = startContainer();
            }
            ensureDatabaseExists(connectionInfo);
        }
        return connectionInfo;
    }

    private static ConnectionInfo startContainer() {
        try {
            MySQLContainer<?> container = new MySQLContainer<>(
                    DockerImageName.parse("mysql:8.0.43").asCompatibleSubstituteFor("mysql"))
                    .withDatabaseName("trellislearn_test")
                    .withUsername("trellis")
                    .withPassword("trellis_test_password");
            container.start();
            Runtime.getRuntime().addShutdownHook(new Thread(container::stop));
            return new ConnectionInfo(container.getJdbcUrl(), container.getUsername(), container.getPassword(),
                    "testcontainers-mysql-8.0.43");
        } catch (RuntimeException ex) {
            throw new IllegalStateException(
                    "未配置 TRELLIS_TEST_MYSQL_URL 且 Testcontainers/Docker 不可用；本测试必须使用真实 MySQL 8.0.43，禁止以 H2 替代",
                    ex);
        }
    }

    private static void ensureDatabaseExists(ConnectionInfo info) {
        String prefix = "jdbc:mysql://";
        if (!info.jdbcUrl().startsWith(prefix)) {
            return;
        }
        String remainder = info.jdbcUrl().substring(prefix.length());
        int slash = remainder.indexOf('/');
        if (slash < 0) {
            return;
        }
        String authority = remainder.substring(0, slash);
        String rest = remainder.substring(slash + 1);
        int queryIndex = rest.indexOf('?');
        String database = queryIndex >= 0 ? rest.substring(0, queryIndex) : rest;
        String query = queryIndex >= 0 ? rest.substring(queryIndex) : "";
        if (database.isBlank()) {
            return;
        }
        String adminUrl = prefix + authority + "/" + query;
        try (Connection connection = DriverManager.getConnection(adminUrl, info.username(), info.password());
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE IF NOT EXISTS `" + database
                    + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        } catch (SQLException ex) {
            throw new IllegalStateException("创建/校验测试数据库失败: " + adminUrl, ex);
        }
    }

    public static Connection openConnection() throws SQLException {
        ConnectionInfo info = connectionInfo();
        return DriverManager.getConnection(info.jdbcUrl(), info.username(), info.password());
    }

    public static String queryVersion(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT VERSION()");
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getString(1);
        }
    }

    public static void assertRealMySql8043(Connection connection) throws SQLException {
        String version = queryVersion(connection);
        assertTrue(version.startsWith(REQUIRED_MYSQL_VERSION),
                "必须使用真实 MySQL " + REQUIRED_MYSQL_VERSION + "，实际版本: " + version);
    }

    public static Flyway flyway(String targetVersion) {
        ConnectionInfo info = connectionInfo();
        var configuration = Flyway.configure()
                .dataSource(info.jdbcUrl(), info.username(), info.password())
                .locations("classpath:db/migration")
                .cleanDisabled(false);
        if (targetVersion != null) {
            configuration.target(targetVersion);
        }
        return configuration.load();
    }

    public static MigrateResult cleanAndMigrate(String targetVersion) {
        Flyway flyway = flyway(targetVersion);
        flyway.clean();
        return flyway.migrate();
    }

    public static int count(String tableName, String whereClause, Object... params) throws SQLException {
        String sql = "SELECT COUNT(*) FROM " + tableName + (whereClause == null ? "" : " WHERE " + whereClause);
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, params);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt(1);
            }
        }
    }

    public static SQLException expectSqlFailure(Connection connection, String sql, Object... params) {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, params);
            statement.executeUpdate();
            fail("预期 SQL 执行失败但实际成功: " + sql);
        } catch (SQLException ex) {
            return ex;
        }
        return null;
    }

    public static SQLException expectSqlFailure(Connection connection, String sql) {
        return expectSqlFailure(connection, sql, new Object[0]);
    }

    public static long insertReturningKey(Connection connection, String sql, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(statement, params);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("未返回自增主键: " + sql);
                }
                return keys.getLong(1);
            }
        }
    }

    public static void bind(PreparedStatement statement, Object... params) throws SQLException {
        List<Object> values = new ArrayList<>();
        for (Object param : params) {
            values.add(param);
        }
        for (int i = 0; i < values.size(); i++) {
            statement.setObject(i + 1, values.get(i));
        }
    }

    public static void execute(Connection connection, String sql, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, params);
            statement.executeUpdate();
        }
    }

    public static List<String> queryStrings(Connection connection, String sql, Object... params) throws SQLException {
        List<String> results = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, params);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    results.add(resultSet.getString(1));
                }
            }
        }
        return results;
    }
}

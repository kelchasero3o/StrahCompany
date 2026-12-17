package ru.insurance.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class AppConfig {
    private final Properties properties = new Properties();

    public AppConfig() {
        String file = System.getProperty("config.file", "config/application.properties");
        Path path = Path.of(file);
        if (Files.isRegularFile(path)) {
            try (InputStream input = Files.newInputStream(path)) {
                properties.load(input);
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read external configuration: " + path, e);
            }
        }
    }

    public String get(String property, String environment, String fallback) {
        String env = System.getenv(environment);
        if (env != null && !env.isBlank()) return env.trim();
        return properties.getProperty(property, fallback).trim();
    }

    public String get(String property, String fallback) {
        return properties.getProperty(property, fallback).trim();
    }

    public int getInt(String property, String environment, int fallback) {
        return Integer.parseInt(get(property, environment, Integer.toString(fallback)));
    }

    public boolean getBoolean(String property, String environment, boolean fallback) {
        return Boolean.parseBoolean(get(property, environment, Boolean.toString(fallback)));
    }

    public String serverHost() { return get("server.host", "SERVER_HOST", "0.0.0.0"); }
    public int serverPort() { return getInt("server.port", "SERVER_PORT", 8080); }
    public String dbUrl() { return get("db.url", "DB_URL", "jdbc:postgresql://localhost:5432/insurance"); }
    public String dbUser() { return get("db.user", "DB_USER", "insurance"); }
    public String dbPassword() { return get("db.password", "DB_PASSWORD", ""); }
    public int dbPoolSize() { return getInt("db.pool-size", "DB_POOL_SIZE", 12); }
    public boolean cookieSecure() { return getBoolean("cookie.secure", "COOKIE_SECURE", false); }
    public int sessionTtlDays() { return getInt("session.ttl-days", "SESSION_TTL_DAYS", 14); }
    public String bootstrapUsername() { return get("bootstrap.admin.username", "BOOTSTRAP_ADMIN_USERNAME", "ceo"); }
    public String bootstrapPassword() { return get("bootstrap.admin.password", "BOOTSTRAP_ADMIN_PASSWORD", ""); }
    public String bootstrapFullName() {
        return get("bootstrap.admin.full-name", "BOOTSTRAP_ADMIN_FULL_NAME", "CEO страховой компании");
    }
    public String logDirectory() { return get("logs.directory", "LOG_DIR", "logs"); }
    public String timezone() { return get("app.timezone", "APP_TIMEZONE", "Europe/Moscow"); }
    public boolean demoDataEnabled() { return getBoolean("demo.enabled", "DEMO_DATA_ENABLED", false); }
    public String demoAccountPassword() { return get("demo.account-password", "DEMO_ACCOUNT_PASSWORD", ""); }
}

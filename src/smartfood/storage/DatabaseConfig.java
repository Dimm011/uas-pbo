package smartfood.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Konfigurasi koneksi database MySQL dari file db.properties dan environment variable.
 */
public record DatabaseConfig(boolean enabled, String url, String user, String password) {
    private static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/smartfood_inventory?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Jakarta";

    public static DatabaseConfig load() {
        Properties props = new Properties();
        Path[] candidates = {
                Path.of("db.properties"),
                Path.of("SmartFoodInventory", "db.properties")
        };
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) {
                try (InputStream is = Files.newInputStream(p)) {
                    props.load(is);
                    break;
                } catch (IOException ignored) {
                }
            }
        }

        boolean enabled = Boolean.parseBoolean(envOrProp("SMARTFOOD_DB_ENABLED", props, "db.enabled", "true"));
        String url = envOrProp("SMARTFOOD_DB_URL", props, "db.url", DEFAULT_URL);
        String user = envOrProp("SMARTFOOD_DB_USER", props, "db.user", "root");
        String password = envOrProp("SMARTFOOD_DB_PASSWORD", props, "db.password", "");
        return new DatabaseConfig(enabled, url, user, password);
    }

    private static String envOrProp(String envKey, Properties props, String propKey, String fallback) {
        String env = System.getenv(envKey);
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        String val = props.getProperty(propKey);
        return val != null ? val.trim() : fallback;
    }

    /** Ekstrak nama database dari URL JDBC MySQL, atau null jika tidak tersedia. */
    public String databaseName() {
        int schemeEnd = url.indexOf("://");
        if (schemeEnd < 0) return null;
        int slash = url.indexOf('/', schemeEnd + 3);
        if (slash < 0 || slash + 1 >= url.length()) return null;
        int query = url.indexOf('?', slash + 1);
        String name = query < 0 ? url.substring(slash + 1) : url.substring(slash + 1, query);
        return name.isBlank() ? null : name;
    }

    /** URL JDBC server tanpa nama database, untuk menjalankan CREATE DATABASE IF NOT EXISTS. */
    public String serverBaseUrl() {
        int schemeEnd = url.indexOf("://");
        if (schemeEnd < 0) return url;
        int slash = url.indexOf('/', schemeEnd + 3);
        if (slash < 0) return url;
        int query = url.indexOf('?', slash + 1);
        String prefix = url.substring(0, slash + 1);
        return query < 0 ? prefix : prefix + url.substring(query);
    }
}

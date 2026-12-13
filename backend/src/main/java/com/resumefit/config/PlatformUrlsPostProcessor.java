package com.resumefit.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Hosting platforms (Render, Heroku-style) hand out connection strings, not Spring properties:
 * <ul>
 *   <li>{@code DATABASE_URL=postgresql://user:pass@host:5432/db} → JDBC URL + username + password</li>
 *   <li>{@code REDIS_URL=redis://host:6379} → {@code spring.data.redis.url}</li>
 * </ul>
 * An explicit {@code DB_URL} still wins, so local and docker-compose setups are unaffected.
 */
public class PlatformUrlsPostProcessor implements EnvironmentPostProcessor, Ordered {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication application) {
        Map<String, Object> props = new HashMap<>();
        String db = env.getProperty("DATABASE_URL");
        if (hasText(db) && !hasText(env.getProperty("DB_URL"))) {
            props.putAll(jdbcProperties(db));
        }
        String redis = env.getProperty("REDIS_URL");
        if (hasText(redis)) {
            props.put("spring.data.redis.url", redis.strip());
        }
        if (!props.isEmpty()) {
            env.getPropertySources().addFirst(new MapPropertySource("platformUrls", props));
        }
    }

    /** postgres(ql)://user:pass@host[:port]/db[?query] → spring.datasource.url/username/password. */
    static Map<String, Object> jdbcProperties(String databaseUrl) {
        URI uri = URI.create(databaseUrl.strip());
        String scheme = uri.getScheme();
        if (!"postgres".equals(scheme) && !"postgresql".equals(scheme)) {
            throw new IllegalStateException("DATABASE_URL must start with postgres:// or postgresql://");
        }
        int port = uri.getPort() == -1 ? 5432 : uri.getPort();
        String jdbc = "jdbc:postgresql://" + uri.getHost() + ":" + port + uri.getRawPath()
                + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
        Map<String, Object> props = new HashMap<>();
        props.put("spring.datasource.url", jdbc);
        String userInfo = uri.getRawUserInfo();
        if (userInfo != null) {
            int colon = userInfo.indexOf(':');
            props.put("spring.datasource.username", decode(colon < 0 ? userInfo : userInfo.substring(0, colon)));
            if (colon >= 0) props.put("spring.datasource.password", decode(userInfo.substring(colon + 1)));
        }
        return props;
    }

    private static String decode(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}

package ru.avangard.ibmobileat.config;

import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static java.nio.charset.StandardCharsets.UTF_8;

public final class Config {
    private static final ThreadLocal<String> ENV = new ThreadLocal<>();
    private static final Map<String, Properties> CACHE = new ConcurrentHashMap<>();

    public static void setEnv(String env) {
        if (env == null) ENV.remove();
        else ENV.set(env);
    }

    public static String get(String key) {
        String env = Objects.requireNonNullElse(ENV.get(), "dev");
        return Objects.requireNonNull(CACHE.computeIfAbsent(env, name ->
                        load(Path.of(System.getProperty("user.home"), ".ibmobile", name + ".properties")
                                .toUri().toString())).getProperty(key),
                "Отсутствует параметр " + key + " для контура " + env);
    }

    public static Properties load(String source) {
        try (var in = new InputStreamReader(URI.create(source).toURL().openStream(), UTF_8.newDecoder())) {
            Properties properties = new Properties();
            properties.load(in);
            properties.values().removeIf(value -> value.toString().isBlank());
            return properties;
        } catch (IOException e) {
            throw new UncheckedIOException(source, e);
        }
    }
}
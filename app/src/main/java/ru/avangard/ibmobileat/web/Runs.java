package ru.avangard.ibmobileat.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.qameta.allure.*;
import jakarta.annotation.PreDestroy;
import org.junit.platform.launcher.core.*;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;

import static java.nio.file.StandardCopyOption.*;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectUniqueId;
import static org.springframework.util.FileSystemUtils.deleteRecursively;

@Component
public class Runs {
    private static final Path ROOT = Path.of(System.getProperty("user.home"), ".ibmobile", "runs");
    private static final ObjectMapper JSON = new ObjectMapper();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Object reportLock = new Object();
    private String activeId;

    public enum Status {
        RUNNING, COMPLETED, INTERRUPTED
    }

    public record Run(String id, String name, long startedAt, long finishedAt, Status status) {
        public String date() {
            return Instant.ofEpochMilli(startedAt).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
        }

        public boolean published() {
            return Files.isDirectory(ROOT.resolve(id).resolve("allure"));
        }

        public boolean canGenerate() {
            Path dir = ROOT.resolve(id);
            return status == Status.COMPLETED
                    && Files.notExists(dir.resolve("allure"))
                    && Files.isDirectory(dir.resolve("allure-results"));
        }
    }

    synchronized boolean start(String name, List<Catalog.Row> rows) throws IOException {
        if (activeId != null) return false;
        Run run = new Run(UUID.randomUUID().toString(), name,
                System.currentTimeMillis(), 0, Status.RUNNING);
        Files.createDirectories(ROOT.resolve(run.id()).resolve("allure-results"));
        save(run);
        activeId = run.id();
        try {
            executor.execute(() -> execute(run, rows));
        } catch (RuntimeException | Error e) {
            activeId = null;
            throw e;
        }
        return true;
    }

    private void execute(Run run, List<Catalog.Row> rows) {
        Status status = Status.INTERRUPTED;
        try {
            Allure.setLifecycle(new AllureLifecycle(new FileSystemResultsWriter(
                    ROOT.resolve(run.id()).resolve("allure-results"))));

            for (String env : List.of("dev", "preprod", "prod")) {
                var selectors = rows.stream().filter(row -> row.env().equals(env))
                        .map(row -> selectUniqueId(row.id())).toList();
                if (selectors.isEmpty()) continue;
                System.setProperty("env", env);
                LauncherFactory.create().execute(LauncherDiscoveryRequestBuilder.request()
                        .selectors(selectors)
                        .configurationParameter("junit.jupiter.execution.parallel.enabled",
                                Boolean.toString(env.equals("dev")))
                        .build());
            }
            status = Status.COMPLETED;
        } finally {
            System.clearProperty("env");
            finish(run, status);
        }
    }

    private void finish(Run run, Status status) {
        try {
            save(new Run(run.id(), run.name(), run.startedAt(), System.currentTimeMillis(), status));
            if (status == Status.COMPLETED) generate(run.id());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            synchronized (this) {
                activeId = null;
            }
        }
    }

    boolean generate(String id) throws IOException {
        synchronized (reportLock) {
            Path dir = ROOT.resolve(id);
            Path metadata = dir.resolve("run.json");
            if (!Files.isRegularFile(metadata) || !JSON.readValue(metadata.toFile(), Run.class).canGenerate())
                return false;

            Path temp = dir.resolve("allure.tmp");
            Path results = dir.resolve("allure-results");
            deleteRecursively(temp);
            new ReportGenerator(ConfigurationBuilder.bundled().build()).generate(temp, results);
            Files.move(temp, dir.resolve("allure"), ATOMIC_MOVE);
            deleteRecursively(results);
            return true;
        }
    }

    synchronized List<Run> list() throws IOException {
        if (!Files.exists(ROOT)) return List.of();
        List<Run> runs = new ArrayList<>();
        try (var dirs = Files.list(ROOT)) {
            for (Path dir : dirs.toList()) {
                Path file = dir.resolve("run.json");
                if (!Files.isRegularFile(file)) continue;
                Run run = JSON.readValue(file.toFile(), Run.class);
                if (run.status() == Status.RUNNING && !run.id().equals(activeId))
                    run = new Run(run.id(), run.name(), run.startedAt(), 0, Status.INTERRUPTED);
                runs.add(run);
            }
        }
        runs.sort(Comparator.comparingLong(Run::startedAt).reversed());
        return runs;
    }

    private void save(Run run) throws IOException {
        Path dir = ROOT.resolve(run.id());
        Path temp = dir.resolve("run.json.tmp");
        JSON.writeValue(temp.toFile(), run);
        Files.move(temp, dir.resolve("run.json"), ATOMIC_MOVE, REPLACE_EXISTING);
    }

    @PreDestroy
    void shutdown() {
        executor.close();
    }
}
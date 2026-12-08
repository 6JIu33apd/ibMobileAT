package ru.avangard.ibmobileat.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.qameta.allure.*;
import jakarta.annotation.PreDestroy;
import org.junit.platform.launcher.core.*;
import org.springframework.stereotype.Component;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
    private static final Logger LOG = LoggerFactory.getLogger(Runs.class);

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
    }

    synchronized boolean start(String name, List<Catalog.Row> rows) throws IOException {
        if (activeId != null) return false;
        Run run = new Run(UUID.randomUUID().toString(), name,
                System.currentTimeMillis(), 0, Status.RUNNING);
        Files.createDirectories(ROOT.resolve(run.id()).resolve("allure-results"));
        save(run);
        executor.execute(() -> execute(run, rows));
        activeId = run.id();
        return true;
    }

    private void execute(Run run, List<Catalog.Row> rows) {
        Status status = Status.INTERRUPTED;
        try {
            LOG.info("Run {} started: {} methods", run.id(), rows.size());
            Allure.setLifecycle(new AllureLifecycle(new FileSystemResultsWriter(
                    ROOT.resolve(run.id()).resolve("allure-results"))));

            for (String env : List.of("dev", "preprod", "prod")) {
                var selectors = rows.stream().filter(row -> row.env().equals(env))
                        .map(row -> selectUniqueId(row.id())).toList();
                if (selectors.isEmpty()) continue;
                LOG.info("Run {}: env={}, methods={}", run.id(), env, selectors.size());
                System.setProperty("env", env);
                LauncherFactory.create().execute(LauncherDiscoveryRequestBuilder.request()
                        .selectors(selectors)
                        .configurationParameter("junit.jupiter.execution.parallel.enabled",
                                Boolean.toString(env.equals("dev")))
                        .build());
            }
            status = Status.COMPLETED;
        } catch (RuntimeException e) {
            LOG.error("Run {} execution failed", run.id(), e);
        } finally {
            System.clearProperty("env");
            finish(run, status);
        }
    }

    private void finish(Run run, Status status) {
        try {
            save(new Run(run.id(), run.name(), run.startedAt(), System.currentTimeMillis(), status));
            LOG.info("Run {} finished: {}", run.id(), status);
            if (status == Status.COMPLETED && !ensureReport(run.id()))
                LOG.warn("Run {} report unavailable", run.id());
        } catch (IOException | RuntimeException e) {
            LOG.error("Run {} finalization failed", run.id(), e);
        } finally {
            synchronized (this) {
                activeId = null;
            }
        }
    }

    boolean ensureReport(String id) throws IOException {
        Path dir = ROOT.resolve(id);
        Path report = dir.resolve("allure");
        if (Files.isDirectory(report)) return true;

        synchronized (reportLock) {
            if (Files.isDirectory(report)) return true;
            Path metadata = dir.resolve("run.json");
            Path results = dir.resolve("allure-results");
            if (!Files.isRegularFile(metadata) || !Files.isDirectory(results)
                    || JSON.readValue(metadata.toFile(), Run.class).status() != Status.COMPLETED)
                return false;

            Path temp = dir.resolve("allure.tmp");
            deleteRecursively(temp);
            new ReportGenerator(ConfigurationBuilder.bundled().build()).generate(temp, results);
            Files.move(temp, report, ATOMIC_MOVE);
            LOG.info("Run {} report published", id);
            return true;
        }
    }

    synchronized List<Run> list() throws IOException {
        if (!Files.exists(ROOT)) return List.of();
        List<Run> runs = new ArrayList<>();
        try (var dirs = Files.newDirectoryStream(ROOT)) {
            for (Path dir : dirs) {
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
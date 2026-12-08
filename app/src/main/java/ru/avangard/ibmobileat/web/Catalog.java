package ru.avangard.ibmobileat.web;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.platform.engine.TestTag;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.io.IOException;
import java.lang.annotation.Annotation;
import java.util.*;

import static java.util.stream.Collectors.*;
import static org.junit.platform.commons.support.AnnotationSupport.findAnnotation;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectPackage;
import static org.springframework.http.HttpStatus.*;

@Controller
public class Catalog {
    public record Row(String id, String name, String method, String className,
                      String epic, String feature, String env) {}

    private final Map<String, Map<String, List<Row>>> groups;
    private final List<String> features;
    private final Runs runs;

    Catalog(Runs runs) {
        this.runs = runs;
        var request = LauncherDiscoveryRequestBuilder.request()
                .selectors(selectPackage("ru.avangard.ibmobileat.tests")).build();
        var plan = LauncherFactory.create().discover(request);
        groups = plan.getRoots().stream().flatMap(root -> plan.getDescendants(root).stream())
                .filter(test -> test.getSource().orElse(null) instanceof MethodSource)
                .map(Catalog::row)
                .sorted(Comparator.comparing(Row::className).thenComparing(Row::name))
                .collect(groupingBy(Row::epic, TreeMap::new, groupingBy(Row::feature, TreeMap::new, toList())));
        features = groups.values().stream().flatMap(group -> group.keySet().stream()).distinct().sorted().toList();
    }

    private static Row row(TestIdentifier test) {
        var source = (MethodSource) test.getSource().orElseThrow();
        var tags = test.getTags();
        if (tags.contains(TestTag.create("prod")) && tags.contains(TestTag.create("preprod")))
            throw new IllegalStateException("Указано несколько контуров: " + test.getUniqueId());
        var env = tags.contains(TestTag.create("prod")) ? "prod"
                : tags.contains(TestTag.create("preprod")) ? "preprod" : "dev";
        var epic = label(source, Epic.class).map(Epic::value).orElse("Без эпика");
        var feature = label(source, Feature.class).map(Feature::value).orElse("Без фичи");
        return new Row(test.getUniqueId(), test.getDisplayName(), source.getMethodName(),
                source.getClassName(), epic, feature, env);
    }

    private static <A extends Annotation> Optional<A> label(MethodSource source, Class<A> type) {
        return findAnnotation(source.getJavaMethod(), type)
                .or(() -> findAnnotation(source.getJavaClass(), type))
                .or(() -> findAnnotation(source.getJavaClass().getEnclosingClass(), type));
    }

    @GetMapping("/")
    ModelAndView home() {
        return new ModelAndView("index", Map.of("groups", groups, "features", features));
    }

    @GetMapping("/runs")
    ModelAndView runs() throws IOException {
        return new ModelAndView("index", Map.of("runsPage", true, "runs", runs.list()));
    }

    @PostMapping("/runs")
    String start(@RequestParam MultiValueMap<String, String> form) throws IOException {
        var name = form.getFirst("name");
        var ids = Set.copyOf(form.getOrDefault("methods", List.of()));
        var rows = groups.values().stream().flatMap(group -> group.values().stream())
                .flatMap(Collection::stream).filter(row -> ids.contains(row.id())).toList();
        if (name == null || name.isBlank() || rows.isEmpty() || rows.size() != ids.size())
            throw new ResponseStatusException(BAD_REQUEST);
        if (rows.stream().anyMatch(row -> !row.env().equals("dev")
                && !"on".equals(form.getFirst(row.env()))))
            throw new ResponseStatusException(FORBIDDEN);
        return runs.start(name.strip(), rows) ? "redirect:/runs" : "redirect:/?busy";
    }

    @PostMapping("/runs/{id}/report")
    String report(@PathVariable UUID id) throws IOException {
        if (!runs.ensureReport(id.toString()))
            throw new ResponseStatusException(CONFLICT);
        return "redirect:/runs/" + id + "/allure/";
    }
}
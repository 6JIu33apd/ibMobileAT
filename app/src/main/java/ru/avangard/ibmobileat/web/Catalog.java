package ru.avangard.ibmobileat.web;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.platform.engine.TestTag;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.ModelAndView;

import java.lang.annotation.Annotation;
import java.util.*;

import static java.util.stream.Collectors.*;
import static org.junit.platform.commons.support.AnnotationSupport.findAnnotation;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectPackage;

@Controller
public class Catalog {
    public record Row(String id, String name, String method, String className,
                      String epic, String feature, String env) {}

    private final Map<String, Map<String, List<Row>>> groups;
    private final List<String> features;

    Catalog() {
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
    ModelAndView runs() {
        return new ModelAndView("index", "runsPage", true);
    }
}

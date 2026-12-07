package ru.avangard.ibmobileat.api;

import io.qameta.allure.Allure;
import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.authentication.ExplicitNoAuthScheme;
import io.restassured.common.config.NumberReturnType;
import io.restassured.config.*;
import io.restassured.filter.*;
import io.restassured.response.Response;
import io.restassured.specification.*;
import ru.avangard.ibmobileat.config.Config;
import ru.avangard.ibmobileat.core.Session;
import ru.avangard.ibmobileat.tools.SchemaDraft;

import java.time.Duration;
import java.util.*;

import static io.restassured.http.ContentType.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.fail;

public final class HttpFilter implements Filter {
    public static final RestAssuredConfig CONFIG = RestAssuredConfig.config().httpClient(HttpClientConfig.httpClientConfig().connectTimeout(Duration.ofSeconds(10)).readTimeout(Duration.ofMinutes(2))).jsonConfig(JsonConfig.jsonConfig().numberReturnType(NumberReturnType.BIG_DECIMAL));
    private static final AllureRestAssured ALLURE = new AllureRestAssured();
    private static final boolean SCHEMA_DRAFT = !Boolean.parseBoolean(System.getProperty("schemaDraft.skip", "true"));

    @Override
    public Response filter(FilterableRequestSpecification request, FilterableResponseSpecification responseSpec, FilterContext context) {
        String path = request.getUserDefinedPath();
        String method = request.getMethod();
        Endpoint endpoint = Arrays.stream(Endpoint.values())
                .filter(e -> e.method.name().equals(method) && path.startsWith(e.basePath) && path.equals(e.path()))
                .findFirst().orElseThrow();

        return Allure.step("Запрос " + path, () -> {
            Object docType = SCHEMA_DRAFT ? request.getFormParams().get("doc_type") : null;
            prepare(request, endpoint);
            Response response = ALLURE.filter(request, responseSpec, context);
            int status = response.statusCode();
            if (status != 200)
                fail("Ошибка сервера: HTTP %s, %s %s: %s", status, method, path, response.asString());
            if (SCHEMA_DRAFT)
                SchemaDraft.capture(endpoint, docType, response);
            return response;
        });
    }

    private static void prepare(FilterableRequestSpecification request, Endpoint endpoint) {
        request.baseUri(Config.get("baseurl")).formParam("uid", "594874414557102");
        if (endpoint != Endpoint.AUTH_LOGIN && !(request.getAuthenticationScheme() instanceof ExplicitNoAuthScheme) && !request.getFormParams().containsKey("ticket"))
            request.formParam("ticket", Session.current().ticket());

        if (endpoint.contentType == MULTIPART) {
            request.contentType(MULTIPART);
            var params = new LinkedHashMap<>(request.getFormParams());
            params.forEach((name, value) -> request.removeFormParam(name).multiPart(name, value, TEXT.withCharset(UTF_8)));
            Allure.attachment("Параметры запроса", params.toString());
        } else request.contentType(endpoint.contentType.withCharset(UTF_8));
    }
}
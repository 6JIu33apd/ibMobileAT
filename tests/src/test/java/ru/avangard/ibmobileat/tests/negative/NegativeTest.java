package ru.avangard.ibmobileat.tests.negative;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import ru.avangard.ibmobileat.api.Endpoint;
import ru.avangard.ibmobileat.core.BaseTest;
import ru.avangard.ibmobileat.core.Session;
import ru.avangard.ibmobileat.tests.Section;

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Stream;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static ru.avangard.ibmobileat.api.ErrorCode.AUTHORIZATION_REQUIRED;
import static ru.avangard.ibmobileat.api.ErrorCode.SESSION_EXPIRED;
import static ru.avangard.ibmobileat.api.ResponseCheck.error;

@Epic(Section.NEGATIVE)
@Feature("Общие негативные")
@ResourceLock("prepared_doc")
public class NegativeTest extends BaseTest {

    static Stream<Endpoint> endpoints() {
        return Arrays.stream(Endpoint.values())
                .filter(e -> e != Endpoint.AUTH_LOGIN && e != Endpoint.AUTH_LOGOUT);
    }

    static Stream<Arguments> invalidTicketCases() {
        return endpoints().flatMap(e -> Stream.of(
                arguments(e, named("без тикета", Map.of())),
                arguments(e, named("с пустым тикетом", Map.of("ticket", ""))),
                arguments(e, named("с левым тикетом", Map.of("ticket", "D6evIЕBf021р653974IffпNлPgoZhPWDВBTzr7TF")))
        ));
    }

    @NoLogin
    @ParameterizedTest(name = "Запрос {0} {1} отклоняется")
    @MethodSource("invalidTicketCases")
    void invalidTicket(Endpoint endpoint, Map<String, String> params) {
        error(given().auth().none().formParams(params).post(endpoint.path()), AUTHORIZATION_REQUIRED);
    }

    @ParameterizedTest(name = "Запрос {0} с истекшим тикетом отклоняется")
    @MethodSource("endpoints")
    void revokedTicket(Endpoint endpoint) {
        var session = Session.current();
        session.logout();
        error(given().auth().none().formParam("ticket", session.ticket()).post(endpoint.path()), SESSION_EXPIRED);
    }
}

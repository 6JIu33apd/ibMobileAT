package ru.avangard.ibmobileat.core;

import io.restassured.response.Response;
import ru.avangard.ibmobileat.config.Config;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static ru.avangard.ibmobileat.api.Endpoint.*;
import static ru.avangard.ibmobileat.api.ResponseCheck.*;

public record Session(Response loginResponse, String ticket) {
    private static final ThreadLocal<Session> CURRENT = new ThreadLocal<>();

    public static void open(String loginKey) {
        Response response = given().formParam("login", Config.get(loginKey == null ? "login" : loginKey))
                .formParam("password", Config.get("password")).post(AUTH_LOGIN.path());
        success(response);
        String ticket = response.path("ticket");
        assertThat(ticket).as("Тикет").isNotBlank();
        CURRENT.set(new Session(response, ticket));
    }

    public static Session current() {
        return CURRENT.get();
    }

    public void logout() {
        Response response = given().delete(AUTH_LOGOUT.path());
        CURRENT.remove();
        matchesSchema(response, AUTH_LOGOUT.schema());
    }

    public static void close() {
        try {
            var session = current();
            if (session != null) session.logout();
        } catch (Exception | AssertionError ignored) {
        } finally {
            CURRENT.remove();
            Config.setEnv(null);
        }
    }
}

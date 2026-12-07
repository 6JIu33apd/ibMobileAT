package ru.avangard.ibmobileat.core;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import ru.avangard.ibmobileat.api.AuthMethod;
import ru.avangard.ibmobileat.config.Config;

import java.util.List;

import static io.restassured.RestAssured.given;
import static ru.avangard.ibmobileat.api.Endpoint.*;
import static ru.avangard.ibmobileat.api.ResponseCheck.*;

public final class Confirm {
    public static RequestSpecification authMethod(AuthMethod method, Response prepared) {
        return given().formParam("secure", switch (method) {
            case NONE -> List.of(secure(method.name(), prepared.path("noneAuthInit.code")));
            case SCRETCH -> {
                success(given().post(SHOW_SCRETCH.path()));
                yield List.of(secure(method.name(), Config.get("scretch")));
            }
            case SMSPWD -> {
                String password = Config.get("password");
                success(given().formParam("password", password).post(CHECK_PASSWORD.path()));
                success(given().post(SEND_CONFIRM_SMS.path()));
                yield List.of(secure("SMS", Config.get("sms")), secure("PWD", password));
            }
        });
    }

    private static String secure(String method, String value) {
        return JsonNodeFactory.instance.objectNode().put("authMethod", method).put("authToken", value).toString();
    }
}

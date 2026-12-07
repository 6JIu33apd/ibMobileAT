package ru.avangard.ibmobileat.tests.auth;

import io.qameta.allure.*;
import org.junit.jupiter.api.*;
import ru.avangard.ibmobileat.core.*;
import ru.avangard.ibmobileat.tests.Section;

import static io.restassured.RestAssured.given;
import static ru.avangard.ibmobileat.api.Endpoint.*;
import static ru.avangard.ibmobileat.api.ErrorCode.*;
import static ru.avangard.ibmobileat.api.ResponseCheck.*;

@Epic(Section.AUTH)
@Feature("Логин и логаут")
class AuthTicketTest extends BaseTest {
    @DisplayName("Логин по логину и паролю выдаёт ticket и данные клиента")
    @Test
    void login() {
        matchesSchema(Session.current().loginResponse(), AUTH_LOGIN.schema());
    }

    @Nested
    @Negative
    class Negatives {
        @NoLogin
        @DisplayName("Логин несуществующего пользователя отклоняется")
        @Test
        void unknownLogin() {
            error(given().formParam("login", "no_such_login_qa_000").formParam("password", "x").post(AUTH_LOGIN.path()), WRONG_CREDENTIALS);
        }
    }
}

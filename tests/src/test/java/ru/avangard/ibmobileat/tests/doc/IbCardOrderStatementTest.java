package ru.avangard.ibmobileat.tests.doc;

import io.qameta.allure.Allure;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import ru.avangard.ibmobileat.api.DocType;
import ru.avangard.ibmobileat.core.BaseTest;
import ru.avangard.ibmobileat.core.Confirm;
import ru.avangard.ibmobileat.core.DocContent;
import ru.avangard.ibmobileat.tests.Section;

import java.util.stream.Stream;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static ru.avangard.ibmobileat.api.AuthMethod.SMSPWD;
import static ru.avangard.ibmobileat.api.Endpoint.PREPARE_DOC;
import static ru.avangard.ibmobileat.api.Endpoint.SEND_DOC;
import static ru.avangard.ibmobileat.api.ResponseCheck.matchesSchema;

@ResourceLock("prepared_doc")
@Epic(Section.STATEMENTS)
@Feature("Заявление на выпуск карты")
class IbCardOrderStatementTest extends BaseTest {

    private static final DocType DOC_TYPE = DocType.IB_CARD_ORDER_STATEMENT;

    static Stream<Arguments> statements() {
        return Stream.of(
                argumentSet("MasterCard", 1, 320, "40817810900002946310", true, false),
                argumentSet("Visa", 1, 463, "40817810089250902399", false, true),
                argumentSet("МИР", 1, 858, "40817810800150910097", true, true));
    }

    @ParameterizedTest(name = "Заявление на выпуск карты {argumentSetName}")
    @MethodSource("statements")
    void ibPayRub(Integer cardAccType, Integer cardTypeItemNum, String account, Boolean enableNotifications, Boolean securityNameUsePrev) {
        var docContent = DocContent.load(DOC_TYPE);
        docContent.put("cardAccType", cardAccType)
                .put("account", account)
                .put("enableNotifications", enableNotifications)
                .put("securityNameUsePrev", securityNameUsePrev)
                .put("cardTypeItemNum", cardTypeItemNum);
        var request = given().formParam("doc_type", DOC_TYPE.toString());
//        DocContent.attach(request, docContent, "image.png");
        var prepared = request.formParam("doc_content", docContent.toString()).post(PREPARE_DOC.path());
        Allure.step("Проверки", () -> {
            matchesSchema(prepared, PREPARE_DOC.schema(DOC_TYPE));
            Allure.step("Имя", () -> assertThat(prepared.<String>path("doc.cardholderName")).isEqualTo(docContent.get("cardholderName").asText()));
            Allure.step("Счёт", () -> assertThat(prepared.<String>path("doc.account")).isEqualTo(docContent.get("account").asText()));
            Allure.step("Карта", () -> assertThat(prepared.<Integer>path("doc.cardTypeItemNum")).isEqualTo(docContent.get("cardTypeItemNum").asInt()));
        });
        var sent = Confirm.authMethod(SMSPWD, prepared).post(SEND_DOC.path());
        Allure.step("Проверки", () -> {
            matchesSchema(sent, SEND_DOC.schema(DOC_TYPE));
        });
    }
}

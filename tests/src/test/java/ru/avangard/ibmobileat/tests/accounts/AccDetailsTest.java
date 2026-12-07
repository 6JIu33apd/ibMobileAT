package ru.avangard.ibmobileat.tests.accounts;

import io.qameta.allure.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import ru.avangard.ibmobileat.core.BaseTest;
import ru.avangard.ibmobileat.tests.Section;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static ru.avangard.ibmobileat.api.Endpoint.*;
import static ru.avangard.ibmobileat.api.ErrorCode.*;
import static ru.avangard.ibmobileat.api.ResponseCheck.*;

@Epic(Section.ACCOUNTS)
@Feature("Деталка счета")
class AccDetailsTest extends BaseTest {
    static final Arguments[] ACCOUNTS = {
            argumentSet("рублёвый дебетовый", "it.cardAcc && !it.isCredit && it.currency == 'RUR'"),
            argumentSet("валютный дебетовый", "it.cardAcc && !it.isCredit && it.currency != 'RUR'"),
            argumentSet("рублёвый кредитный", "it.isCredit && it.currency == 'RUR'"),
            argumentSet("валютный кредитный", "it.isCredit && it.currency != 'RUR'"),
            argumentSet("рублёвый текущий", "it.currAcc && it.currency == 'RUR'"),
            argumentSet("валютный текущий", "it.currAcc && it.currency != 'RUR'"),
            argumentSet("депозитный", "it.idepAcc")
    };

    @ParameterizedTest(name = "Деталка счёта ({argumentSetName})")
    @FieldSource("ACCOUNTS")
    void details(String condition) {
        var accList = given().post(ACC_LIST.path());
        matchesSchema(accList, ACC_LIST.schema());
        String account = find(accList.jsonPath(), "accounts.account.findAll { " + condition + " }.max { it.otb }?.code");
        var accDetails = given().formParam("account", account).post(ACC_DETAILS.path());
        Allure.step("Проверки", () -> {
            matchesSchema(accDetails, ACC_DETAILS.schema());
            Allure.step("Номер счёта совпадает с запросом", () -> assertThat(accDetails.<String>path("accBalanceDetails[0].account")).isEqualTo(account));
        });
    }

    @Nested
    @Negative
    class Negatives {
        static final Arguments[] INVALID_ACCOUNTS = {
                argumentSet("без счёта", Map.of()),
                argumentSet("с некорректным номером счёта", Map.of("account", "40810817000000002879")),
                argumentSet("с чужим номером счёта", Map.of("account", "40817810700000964730"))
        };

        @ParameterizedTest(name = "Запрос {argumentSetName} отклоняется")
        @FieldSource("INVALID_ACCOUNTS")
        void invalidAccount(Map<String, String> params) {
            error(given().formParams(params).post(ACC_DETAILS.path()), INVALID_PARAMETERS);
        }
    }
}

package ru.avangard.ibmobileat.tests.accounts;

import io.qameta.allure.*;
import org.junit.jupiter.api.*;
import ru.avangard.ibmobileat.core.BaseTest;
import ru.avangard.ibmobileat.core.*;
import ru.avangard.ibmobileat.tests.Section;

import java.util.*;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static ru.avangard.ibmobileat.api.Endpoint.*;
import static ru.avangard.ibmobileat.api.ResponseCheck.*;

@Epic(Section.ACCOUNTS)
@Feature("Список счетов")
class AccListTest extends BaseTest {
    @DisplayName("Список счетов")
    @Test
    void accList() {
        var accList = given().post(ACC_LIST.path());
        Allure.step("Проверки", () -> {
            matchesSchema(accList, ACC_LIST.schema());
            Allure.step("Список содержит уникальные номера счетов", () -> assertThat(accList.<List<String>>path("accounts.account.code"))
                    .isNotEmpty().doesNotHaveDuplicates().allMatch(code -> code.matches("\\d{20}")));
        });
    }
}

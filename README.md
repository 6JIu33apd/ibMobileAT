# ibmobile-api-tests

Контрактные API-тесты ibMobile: строгие схемы ответов, проверка бизнес-логики, бизнес-отказы и технические ошибки.

Стек: Java 25, Maven, JUnit 6, Rest Assured 6, Allure 3, AssertJ, Jackson.

## Быстрый старт

1. JDK 25, Maven.
2. Создать `~/.ibmobile/dev.properties` (`preprod.properties` для _test и `prod.properties` для прода):

```properties
baseurl=http://www.avangard.ru/ibMobile_develop/REST
release=3.20
login=...
loginextra=...
password=...
sms=...
scretch=...
```

3. Запуск из корня проекта в PowerShell (в Git Bash — `./mvnw`):

```powershell
.\mvnw.cmd test                           # dev
.\mvnw.cmd test -Dtest=AccListTest          # один класс
.\mvnw.cmd test -Pall-envs -Dgroups=preprod -Denv=preprod
.\mvnw.cmd test -Pall-envs -Dgroups=prod -Denv=prod
.\mvnw.cmd allure:serve                    # отчёт
```

Обычный JUnit-запуск из IDEA последовательный. 
Для двух потоков на dev добавить VM option `-Djunit.jupiter.execution.parallel.enabled=true` в конфигурацию dev.

## Архитектура и структура

```text
src/test/java/ru/avangard/qa/ibmobile/
  config/   Config                         настройки контуров и логины
  api/      Endpoint, DocType, HttpFilter   метаданные API и транспорт
            ResponseCheck, ErrorCode       проверки ответов и ошибки
  core/     BaseTest, Session              жизненный цикл теста и сессии
            DocContent, Confirm        документы, подтверждение
  tests/    Section, <секция>/<Ручка>Test     тесты и эпики Allure
  tools/    SchemaDraft                    генерация черновиков схем
src/test/resources/
  versions/<релиз>.properties               версии ручек
  schemas/<ручка>/[<doc_type>/]<версия>.json схемы ответов
  schemas/errors/                          схемы ошибок
  doc_content/<doc_type>.json               шаблоны документов
  files/                                   вложения
  junit-platform.properties                 параллельный запуск
  allure.properties                         параметры allure
```

Тесты используют нативный Rest Assured без обёрток над запросами.
`BaseTest` выбирает контур и открывает сессию; 
`HttpFilter` добавляет base URL, uid, ticket, устанавливает Content-Type и отправляет данные в Allure.
`Config` кэширует настройки контуров, 
`Endpoint` — версии API по релизу. 
`release` определяет пути ручек и схем ответов. 
Новый релиз — копия файла версий с изменениями, новые схемы и `release=` в конфигурации контура.
Тайм-ауты: соединение 10 с, ответ 2 мин.

### Контуры и сессии

| Контур | Аннотация | Логины | Параллельность |
|---|---|---|---|
| dev | — | тестовые, мультисессия | 2 потока |
| preprod | `@Tag("preprod")` | только свой логин | 1 поток |
| prod | `@Tag("prod")` | только свой логин | 1 поток |

Тег задаётся на методе или классе. Без тега кейс работает на dev. Для другого контура нужен совпадающий `-Denv`.
Maven по умолчанию исключает оба тега. Для запуска одного контура профиль `-Pall-envs` снимает исключение, а `-Dgroups` выбирает тег.
Одна сессия на тест, контур и сессия изолированы через `ThreadLocal`. 
Вход и логаут автоматические, контекст очищается после кейса. 
`@Login("loginextra")` выбирает ключ логина из конфигурации. 
`@NoLogin` пропускает автоматический вход для теста. 
`given().auth().none()` отключает добавление ticket к конкретному запросу.

При обычном dev-запуске Maven классы выполняются параллельно, кейсы внутри класса — последовательно.
Документы сериализуются через `@ResourceLock("prepared_doc")`: подготовленный документ общий для всех ticket логина. 
Изменённые настройки клиента тест восстанавливает даже при падении.

## Проверки и схемы

| Проверка | Назначение |
|---|---|
| `matchesSchema(response, endpoint.schema())` | контракт ответа |
| `success(response)` | отсутствие признаков отказа |
| `error(response, ErrorCode.X)` | техническая ошибка: код, описание и схема |
| `rejected(response, badItem, errorMessage)` | бизнес-отказ: причина и схема |

JSON Schema draft-04, `additionalProperties: false`, обязательные поля в `required`. 
Для документов — `endpoint.schema(DOC_TYPE)`. Отсутствие утверждённой схемы роняет тест.

Обычный прогон использует утверждённые схемы. При разработке или отладке параметр `-DschemaDraft.skip=false` включает сбор успешных ответов в `.schema-samples/samples/`.
Запустите `SchemaDraft.main()` из корня проекта. В `.schema-samples/drafts/` появится черновик по накопленным образцам. Поле, отсутствующее хотя бы в одном объекте, останется в `properties` и выйдет из `required`.
После проверки перенесите черновик в `src/test/resources/schemas` под именем `<версия>.json` и закрепите значения успешных статусов в `enum`.

## Новая ручка

1. Добавьте в `Endpoint` базовый путь, HTTP-метод и Content-Type, в `versions/<релиз>.properties` — версию.
2. Создайте `tests/<секция>/<Ручка>Test extends BaseTest` с `@Epic` и `@Feature`.
3. Добавьте позитивные и негативные кейсы.
4. Соберите образцы позитивного кейса с `-DschemaDraft.skip=false`, запустите `SchemaDraft.main()` и проверьте черновик перед переносом в ресурсы.
5. Для документа добавьте `DocType`, шаблон `doc_content/<doc_type>.json`, константу `DOC_TYPE` и `@ResourceLock("prepared_doc")` на классе.
6. Для других контуров используйте `@Tag("preprod")` или `@Tag("prod")`.

## Новый тест

```java
@Epic(Section.ACCOUNTS)
@Feature("Список счетов")
class AccListTest extends BaseTest {
    @DisplayName("Список содержит уникальные номера счетов")
    @Test
    void accList() {
        Response response = given().post(ACC_LIST.path());
        matchesSchema(response, ACC_LIST.schema());
        assertThat(response.<List<String>>path("accounts.account.code")).isNotEmpty().doesNotHaveDuplicates();
    }
}
```
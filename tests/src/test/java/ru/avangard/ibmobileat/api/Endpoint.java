package ru.avangard.ibmobileat.api;

import io.restassured.http.*;
import ru.avangard.ibmobileat.config.Config;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static io.restassured.http.ContentType.*;

public enum Endpoint {
    AUTH_LOGIN("/Auth/ticket", Method.POST, URLENC),
    AUTH_LOGOUT("/Auth/ticket", Method.DELETE, URLENC),
    SEND_CONFIRM_SMS("/Auth/send_confirm_sms", Method.POST, URLENC),
    CHECK_PASSWORD("/Auth/check_password", Method.POST, URLENC),
    SHOW_SCRETCH("/Auth/show_scretch", Method.POST, URLENC),
    ACC_LIST("/Statement/acc_list", Method.POST, URLENC),
    ACC_DETAILS("/Statement/acc_details", Method.POST, URLENC),
    FULL_HISTORY("/Doc/full_history", Method.POST, URLENC),
    PRIOR_INFO("/Doc/prior_info", Method.POST, URLENC),
    PREPARE_DOC("/Doc/prepare_doc", Method.POST, MULTIPART),
    IB_INSIDE_PAY_RUB_ATTACHMENTS("/Refs/inside_rur_transfer_attachments", Method.POST, URLENC),
    IB_PAY_RUB_ATTACHMENTS("/Refs/outside_rur_transfer_attachments", Method.POST, URLENC),
    GKU_BY_INN("/Doc/rp_gku_supplier_by_inn", Method.POST, URLENC),
    SEND_DOC("/Doc/send_doc", Method.POST, URLENC);

    private static final Map<String, Properties> VERSIONS = new ConcurrentHashMap<>();
    final String basePath;
    final Method method;
    final ContentType contentType;

    Endpoint(String path, Method method, ContentType contentType) {
        this.basePath = path;
        this.method = method;
        this.contentType = contentType;
    }

    public String path() { return basePath + version(); }

    public String schema(DocType... docType) {
        return "schemas/" + name().toLowerCase() + (docType.length == 0 ? "" : "/" + docType[0]) + version() + ".json";
    }

    private String version() {
        return VERSIONS.computeIfAbsent(Config.get("release"), release ->
                Config.load(Objects.requireNonNull(Endpoint.class.getResource("/versions/" + release + ".properties")).toString())).getProperty(name(),"");
    }
}

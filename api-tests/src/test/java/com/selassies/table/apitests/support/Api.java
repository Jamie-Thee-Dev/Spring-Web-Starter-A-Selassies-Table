package com.selassies.table.apitests.support;

import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;

/** Where the API lives and how every request is sent. */
public final class Api {

    private static final String DEFAULT_BASE_URL = "http://localhost:8080";
    private static final RequestSpecification SPEC = new RequestSpecBuilder()
            .setBaseUri(Settings.get("API_BASE_URL", DEFAULT_BASE_URL))
            .setContentType(ContentType.JSON)
            .setAccept(ContentType.JSON)
            .addFilter(new AllureRestAssured())
            .addFilter(ContractValidation.filter())
            .build();

    private Api() {
    }

    /** Base URL, JSON headers, the Allure request log and the OpenAPI contract check. */
    public static RequestSpecification spec() {
        return SPEC;
    }
}

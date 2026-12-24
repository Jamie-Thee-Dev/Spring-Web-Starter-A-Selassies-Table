package com.selassies.table.apitests.support;

import io.restassured.builder.ResponseSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.specification.ResponseSpecification;

import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

/** The ApiError shape every error response must have, per the OpenAPI components. */
public final class ApiErrors {

    private ApiErrors() {
    }

    public static ResponseSpecification apiError(int status) {
        return new ResponseSpecBuilder()
                .expectStatusCode(status)
                .expectContentType(ContentType.JSON)
                .expectBody("status", equalTo(status))
                .expectBody("error", not(emptyOrNullString()))
                .expectBody("message", not(emptyOrNullString()))
                .expectBody("timestamp", notNullValue())
                .expectBody("fields", notNullValue())
                .build();
    }
}

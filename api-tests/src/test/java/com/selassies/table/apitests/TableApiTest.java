package com.selassies.table.apitests;

import com.selassies.table.apitests.support.Api;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasKey;

@Epic("Selassie's Table API")
@Feature("Tables")
class TableApiTest {

    @Test
    @DisplayName("T1 GET /api/tables lists the seeded tables with every contract field")
    void listsTables() {
        given()
                .spec(Api.spec())
        .when()
                .get("/api/tables")
        .then()
                .statusCode(200)
                .body("label", hasItem("T1"))
                .body("$", everyItem(hasKey("id")))
                .body("$", everyItem(hasKey("label")))
                .body("$", everyItem(hasKey("seats")))
                .body("$", everyItem(hasKey("area")));
    }
}

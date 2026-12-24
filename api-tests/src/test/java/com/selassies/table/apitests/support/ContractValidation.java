package com.selassies.table.apitests.support;

import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.atlassian.oai.validator.report.LevelResolver;
import com.atlassian.oai.validator.report.ValidationReport;
import com.atlassian.oai.validator.restassured.OpenApiValidationFilter;

import java.nio.file.Path;

/**
 * Checks every response against the API's published OpenAPI spec.
 *
 * <p>Two rules are switched off. Request checks are off because negative tests send invalid
 * requests on purpose. "Status not in the spec" is off because the spec leaves out the 201,
 * 204, 400 and 404 responses of the tables and reservations endpoints (see TESTPLAN.md, known
 * findings); tests assert those statuses and their error shape explicitly instead.
 */
final class ContractValidation {

    private static final String DEFAULT_SPEC = "../docs/openapi.yaml";

    private ContractValidation() {
    }

    static OpenApiValidationFilter filter() {
        String specLocation = Path.of(Settings.get("CONTRACT_SPEC", DEFAULT_SPEC)).toUri().toString();
        OpenApiInteractionValidator validator = OpenApiInteractionValidator
                .createForSpecificationUrl(specLocation)
                .withLevelResolver(LevelResolver.create()
                        .withLevel("validation.request", ValidationReport.Level.IGNORE)
                        .withLevel("validation.response.status.unknown", ValidationReport.Level.IGNORE)
                        .build())
                .build();
        return new OpenApiValidationFilter(validator);
    }
}

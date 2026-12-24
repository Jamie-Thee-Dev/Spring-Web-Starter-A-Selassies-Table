# Runs the API test suite. Build from the repository root so the OpenAPI spec is in context:
#   docker build -f api-tests/Dockerfile -t selassies-api-tests .
FROM maven:3.9.13-eclipse-temurin-21

WORKDIR /suite

# Dependencies first, in their own layer, so they are only downloaded when pom.xml changes.
COPY api-tests/pom.xml .
RUN mvn -B -q dependency:go-offline

COPY api-tests/src ./src
COPY api-tests/run-tests.sh .
COPY docs/openapi.yaml ./openapi.yaml

ENV API_BASE_URL=http://localhost:8080 \
    CONTRACT_SPEC=/suite/openapi.yaml

ENTRYPOINT ["sh", "run-tests.sh"]

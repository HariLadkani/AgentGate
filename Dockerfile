# One image recipe for every service module.
# Compose passes MODULE and JAR_NAME. Maven builds that module from the repo root.

FROM maven:3.9-eclipse-temurin-21 AS build
ARG MODULE=services/order-service
ARG JAR_NAME=order-service
WORKDIR /src
COPY pom.xml pom.xml
# Maven reads every <module> in the parent pom, so all module directories must be present.
COPY services services
RUN mvn -B -pl "${MODULE}" -am package

FROM eclipse-temurin:21-jre
ARG MODULE=services/order-service
ARG JAR_NAME=order-service
WORKDIR /app
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app \
    && useradd --system --gid app --no-create-home app
COPY --from=build --chown=app:app /src/${MODULE}/target/${JAR_NAME}.jar /app/service.jar
USER app
ENV SERVER_PORT=8080
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=40s --retries=6 \
    CMD curl -fsS "http://127.0.0.1:$${SERVER_PORT}/actuator/health" || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/service.jar"]

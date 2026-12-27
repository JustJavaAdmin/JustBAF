# Put this file and .dockerignore at the JustBAF repository root for a Git deployment.
FROM maven:3-eclipse-temurin-21-noble AS build
WORKDIR /build
COPY pom.xml ./
COPY src/main/ ./src/main/
# Do not ship the repository's original development credentials in the JAR.
RUN grep -Fq '${JDBC_DATABASE_PASSWORD}' src/main/resources/application.yml \
 && grep -Fq '${KEYCLOAK_CLIENT_SECRET}' src/main/resources/application.yml \
 && ! grep -Eq '\$\{(JDBC_DATABASE_PASSWORD|KEYCLOAK_CLIENT_SECRET):' src/main/resources/application.yml \
 && mvn -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-noble
RUN apt-get update && apt-get install -y --no-install-recommends curl ca-certificates \
 && apt-get clean && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /build/target/JustBAF-*.jar /app/justbaf.jar
COPY justbaf-deployment/config/administration-bootstrap.example.yml /app/config/administration.yml
ENV SPRING_PROFILES_ACTIVE=prod \
    SPRING_CONFIG_ADDITIONAL_LOCATION=file:/app/config/administration.yml
USER 10001:10001
EXPOSE 9090
ENTRYPOINT ["java","-jar","/app/justbaf.jar"]
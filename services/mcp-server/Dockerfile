FROM maven:3.9.9-eclipse-temurin-21 AS build

WORKDIR /workspace

COPY pom.xml pom.xml
COPY checkstyle.xml checkstyle.xml
COPY checkstyle.xml services/mcp-server/checkstyle.xml
COPY services/mcp-server/pom.xml services/mcp-server/pom.xml
COPY services/mcp-server/src services/mcp-server/src

RUN mvn -f services/mcp-server/pom.xml clean package -DskipTests

FROM eclipse-temurin:21-jre

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY --from=build /workspace/services/mcp-server/target/*.jar app.jar

EXPOSE 8084

ENTRYPOINT ["java", "-jar", "/app/app.jar"]

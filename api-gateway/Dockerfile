# Stage 1: Build
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /build

COPY pom.xml .
COPY api-gateway/pom.xml ./api-gateway/pom.xml

RUN mvn -B -f api-gateway/pom.xml dependency:go-offline

COPY api-gateway/src ./api-gateway/src
RUN mvn -B -f api-gateway/pom.xml package -DskipTests spring-boot:repackage

# Stage 2: Run
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/api-gateway/target/*.jar app.jar
EXPOSE 8080 8090
ENTRYPOINT ["java", "-jar", "app.jar"]

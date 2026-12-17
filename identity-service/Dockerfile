# Stage 1: Build
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /build

# Родительский POM для разрешения com.fincore:fincore
COPY pom.xml .
RUN mvn -B -N install

COPY identity-service/pom.xml ./identity-service/pom.xml

RUN mvn -B -f identity-service/pom.xml dependency:go-offline

COPY identity-service/src ./identity-service/src
RUN mvn -B -f identity-service/pom.xml package -DskipTests spring-boot:repackage

# Stage 2: Run
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/identity-service/target/*.jar app.jar
EXPOSE 8081 8091
ENTRYPOINT ["java", "-jar", "app.jar"]

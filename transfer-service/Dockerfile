# Stage 1: Build
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /build

# Родительский POM
COPY pom.xml .
RUN mvn -B -N install

# Собираем и устанавливаем shared контракт (ledger-contract)
COPY ledger-contract/pom.xml ./ledger-contract/pom.xml
COPY ledger-contract/src ./ledger-contract/src
RUN mvn -B -f ledger-contract/pom.xml install -DskipTests

# pom целевого сервиса для кэширования зависимостей
COPY transfer-service/pom.xml ./transfer-service/pom.xml
RUN mvn -B -f transfer-service/pom.xml dependency:go-offline

COPY transfer-service/src ./transfer-service/src
RUN mvn -B -f transfer-service/pom.xml package -DskipTests spring-boot:repackage

# Stage 2: Run
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/transfer-service/target/*.jar app.jar
EXPOSE 8083 8093
ENTRYPOINT ["java", "-jar", "app.jar"]

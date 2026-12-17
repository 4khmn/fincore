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
COPY ledger-service/pom.xml ./ledger-service/pom.xml
RUN mvn -B -f ledger-service/pom.xml dependency:go-offline

COPY ledger-service/src ./ledger-service/src
RUN mvn -B -f ledger-service/pom.xml package -DskipTests spring-boot:repackage

# Stage 2: Run
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/ledger-service/target/*.jar app.jar
EXPOSE 8082 9090 8092
ENTRYPOINT ["java", "-jar", "app.jar"]

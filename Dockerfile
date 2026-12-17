# syntax=docker/dockerfile:1

# ---- build: compile and package (the official Maven image, so nothing is downloaded to get Maven) ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml ./
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline
COPY src/ src/
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests \
    && java -Djarmode=tools -jar target/wallet-ledger-api-*.jar extract --layers --launcher --destination /extracted

# ---- runtime: JRE only, non-root, one layer per dependency group ----
FROM eclipse-temurin:21-jre
RUN groupadd --system --gid 10001 ledger && useradd --system --uid 10001 --gid ledger ledger
WORKDIR /app
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./
USER ledger
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "org.springframework.boot.loader.launch.JarLauncher"]

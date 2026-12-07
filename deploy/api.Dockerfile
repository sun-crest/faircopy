FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
COPY modules modules
COPY apps/server apps/server
RUN ./gradlew :apps:server:bootJar --no-daemon

FROM eclipse-temurin:25-jre
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /src/apps/server/build/libs/faircopy.jar /app/faircopy.jar
ENV FAIRCOPY_PROCESS=api
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/faircopy.jar"]

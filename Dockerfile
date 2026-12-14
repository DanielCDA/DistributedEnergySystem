# syntax=docker/dockerfile:1
# Imagem generica para qualquer modulo: docker build --build-arg MODULE=coordinator .
FROM maven:3.9-eclipse-temurin-21 AS build
ARG MODULE
WORKDIR /src
COPY . .
# Cache do repositorio Maven partilhada entre builds e entre modulos.
# sharing=locked: um build de cada vez usa a cache, por isso so o primeiro descarrega.
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B -pl ${MODULE} -am package -Dmaven.test.skip=true \
        -Daether.connector.http.retryHandler.count=5

FROM eclipse-temurin:21-jre
ARG MODULE
WORKDIR /app
COPY --from=build /src/${MODULE}/target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]

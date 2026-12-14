# Imagem generica para qualquer modulo: docker build --build-arg MODULE=coordinator .
# Compila com Maven dentro do Docker, por isso nao e preciso ter Maven nem Java instalados.
FROM maven:3.9-eclipse-temurin-21 AS build
ARG MODULE
WORKDIR /src
COPY . .
RUN mvn -B -q -pl ${MODULE} -am package -Dmaven.test.skip=true

FROM eclipse-temurin:21-jre
ARG MODULE
WORKDIR /app
# A base de dados H2 fica em /app/data (volume Docker), por isso sobrevive a reinicios
COPY --from=build /src/${MODULE}/target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]

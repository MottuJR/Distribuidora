# Backend para producción (Render, Railway o cualquier servidor con Docker).
# 1) Compila con Maven  2) Corre solo el .jar con una JRE liviana.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package && cp target/*.jar app.jar

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /app/app.jar app.jar
# TieredStopAtLevel=1: arranca más rápido con poco procesador (plan gratis de Render).
# Hora de Argentina: las fechas del día (pedidos, cobros, reportes) se calculan con la zona del servidor.
ENV TZ=America/Argentina/Buenos_Aires \
    SPRING_PROFILES_ACTIVE=prod \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1"
EXPOSE 8081
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Duser.timezone=$TZ -jar app.jar"]

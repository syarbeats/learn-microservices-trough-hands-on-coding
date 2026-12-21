# Generic image for any module. Build the jars first (./mvnw package -DskipTests), then e.g.:
#   docker build --build-arg MODULE=order-service -t shop/order-service .
# docker-compose.apps.yml does this for every service.
FROM eclipse-temurin:21-jre
ARG MODULE
WORKDIR /app
COPY ${MODULE}/target/${MODULE}.jar app.jar
# config-repo is only used by config-server, but copying it everywhere keeps one Dockerfile.
COPY config-repo /app/config-repo
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]

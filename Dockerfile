FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S nook && adduser -S nook -G nook
USER nook

COPY build/libs/nook-api-0.0.1-SNAPSHOT.jar app.jar

ENTRYPOINT ["java", "-jar", "app.jar"]

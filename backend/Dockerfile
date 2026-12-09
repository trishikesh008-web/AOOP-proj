# syntax=docker/dockerfile:1

# ---- build stage: compile and package the Spring Boot jar ----
FROM maven:3.9.9-eclipse-temurin-21 AS build

WORKDIR /build

# Copy the POM first so dependency downloads are cached in their own layer.
COPY pom.xml ./
RUN mvn -B -q -DskipTests dependency:go-offline

COPY src ./src
RUN mvn -B -q -DskipTests package \
    && cp target/slotsnap-backend-1.0.0.jar /build/app.jar

# ---- runtime stage: small JRE image, non-root user, health probe ----
FROM eclipse-temurin:21-jre-alpine

RUN apk add --no-cache curl \
    && addgroup -S slotsnap \
    && adduser -S slotsnap -G slotsnap

WORKDIR /app
COPY --from=build /build/app.jar /app/app.jar

USER slotsnap
EXPOSE 8080

ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"

# exec keeps the JVM as PID 1 so SIGTERM reaches it and shutdown is graceful.
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]

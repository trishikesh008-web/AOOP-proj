# syntax=docker/dockerfile:1

# Full-stack image for the public deployment: it builds the React client, embeds it in the Spring
# Boot jar and serves the app and the API from one port. The local stack in docker-compose.yml keeps
# using backend/Dockerfile, which builds the API only.

# ---- web stage: build the React client into static files ----
FROM node:22-alpine AS web

WORKDIR /web
COPY web/package.json web/package-lock.json ./
RUN npm ci
COPY web/ ./
RUN npm run build

# ---- build stage: package the Spring Boot jar with the client inside it ----
FROM maven:3.9.9-eclipse-temurin-21 AS build

WORKDIR /build
COPY backend/pom.xml ./backend/pom.xml
RUN cd backend && mvn -B -q -DskipTests dependency:go-offline

COPY backend/src ./backend/src
COPY --from=web /web/dist ./web/dist
RUN cd backend && mvn -B -q -DskipTests package \
    && cp target/slotsnap-backend-1.0.0.jar /build/app.jar

# ---- runtime stage: small JRE image, non-root user ----
FROM eclipse-temurin:21-jre-alpine

RUN apk add --no-cache curl \
    && addgroup -S slotsnap \
    && adduser -S slotsnap -G slotsnap

WORKDIR /app
COPY --from=build /build/app.jar /app/app.jar

USER slotsnap
EXPOSE 8080

ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]

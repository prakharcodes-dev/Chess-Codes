# Multi-Stage Dockerfile for Java Multiplayer Chess Server

# Stage 1: Compile Java source code
FROM maven:3.9-eclipse-temurin-17 AS builder
WORKDIR /app
COPY backend /app/backend
RUN mvn -f backend/pom.xml package dependency:copy-dependencies

# Stage 2: Production JRE runtime
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

COPY --from=builder /app/backend/target/classes /app/backend/classes
COPY --from=builder /app/backend/target/dependency /app/backend/lib
COPY backend/migrations /app/backend/migrations
COPY frontend /app/frontend

ENV PORT=9090
EXPOSE 9090

CMD ["java", "-cp", "backend/classes:backend/lib/*", "ChessServe"]

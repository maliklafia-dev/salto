FROM node:24.19.0-bookworm-slim AS frontend
WORKDIR /build/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /build
COPY backend/pom.xml backend/pom.xml
COPY backend/src/ backend/src/
COPY --from=frontend /build/frontend/dist/browser/ frontend/dist/browser/
RUN mvn -B -f backend/pom.xml -DskipTests package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=backend /build/backend/target/foa-pretrade-copilot-0.1.0-SNAPSHOT.jar /app/salto.jar
USER 10001:10001
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-jar", "/app/salto.jar"]

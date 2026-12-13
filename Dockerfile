FROM node:22-bookworm-slim AS frontend
WORKDIR /build
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /build
COPY backend/pom.xml ./
COPY backend/src ./src
COPY --from=frontend /build/dist/ ./src/main/resources/static/
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=backend /build/target/searchsmart-backend-1.0.0.jar ./searchsmart.jar
COPY data/relevance-ground-truth.json ./data/relevance-ground-truth.json
ENV JAVA_TOOL_OPTIONS="-Xmx320m" \
    SERVER_PORT=10000
EXPOSE 10000
ENTRYPOINT ["java", "-jar", "searchsmart.jar"]

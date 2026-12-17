# One container serves both the React UI and the Spring Boot API from the same origin.

# --- 1. Build the React frontend ---
FROM node:22-alpine AS frontend
WORKDIR /app/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# --- 2. Build the Spring Boot jar with the frontend bundled as static content ---
FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /app/backend
COPY backend/pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY backend/src ./src
COPY --from=frontend /app/frontend/dist ./src/main/resources/static
RUN mvn -B -q -DskipTests package

# --- 3. Small runtime image ---
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S kavach && adduser -S kavach -G kavach
COPY --from=backend /app/backend/target/kavach-ai-backend-*.jar app.jar
USER kavach

# Fits Render's 512 MB free instance; Render sets PORT and the app binds to it.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -XX:TieredStopAtLevel=1"
ENV PORT=8080
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]

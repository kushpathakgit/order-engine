
# ==========================================
# Stage 1: Build the Spring Boot application
# ==========================================
FROM maven:3.9.9-eclipse-temurin-21 AS build

WORKDIR /app

# Copy Maven configuration first for dependency caching
COPY pom.xml .

# Download dependencies
RUN mvn -B dependency:go-offline

# Copy application source
COPY src ./src

# Package the application
# Tests were already verified in Task 10.
RUN mvn -B -DskipTests package


# ==========================================
# Stage 2: Run the packaged application
# ==========================================
FROM eclipse-temurin:21-jre

WORKDIR /app

# Create a non-root user
RUN groupadd --system spring \
    && useradd --system --gid spring spring

# Copy only the packaged JAR
COPY --from=build /app/target/*.jar app.jar

# Run as a non-root user
USER spring

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]

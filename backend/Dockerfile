# ==============================================================================
# STAGE 1: Build Stage (Compiling Kotlin/Java classes and Packaging dependencies)
# ==============================================================================
FROM gradle:8.5-jdk17 AS build

# Set working directory for Gradle context inside container
WORKDIR /home/gradle/project

# Copy the entire Multi-Project repository to leverage parent settings.gradle.kts
COPY --chown=gradle:gradle . .

# Warm up Gradle cache and build distribution exclusively for Ktor backend module
RUN gradle :backend:installDist --no-daemon --no-build-cache

# ==============================================================================
# STAGE 2: Lightweight Runtime Stage (Production-ready container)
# ==============================================================================
FROM eclipse-temurin:17-jre-alpine

# Create a non-root group and user for security compliance
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

# Establish clean working directory
WORKDIR /app

# Copy the unpacked distribution packages from build image stage 1
COPY --from=build --chown=appuser:appgroup /home/gradle/project/backend/build/install/backend /app

# Grant secure executable permission on start scripts
RUN chmod +x /app/bin/backend

# Switch to non-privileged security user to avoid root exploit vulnerabilities
USER appuser

# Expose Ktor application Netty production port (default: 8080)
EXPOSE 8080

# Expose environment metadata variables
ENV PORT=8080
ENV KTOR_ENV=production

# Launch backend routing server through official application runner script
ENTRYPOINT ["./bin/backend"]

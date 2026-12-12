# Multi-stage build for the Kainazi One API (Java 21 / Spring Boot).
# Build from repository root:
#   docker build -f backend/Dockerfile -t kainazi-one-api .
#
# Runtime expects SPRING_PROFILES_ACTIVE=prod and the required secrets listed in
# docs/operations.md. Do not bake secrets into the image.

FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /workspace
COPY backend/pom.xml backend/mvnw backend/.mvn ./
COPY backend/src ./src
RUN chmod +x mvnw \
  && ./mvnw -B -DskipTests package \
  && cp target/*.jar /workspace/app.jar

FROM eclipse-temurin:21-jre-jammy AS runtime
RUN groupadd --system kainazi && useradd --system --gid kainazi --home /app kainazi \
  && mkdir -p /var/lib/kainazi/shipping-labels \
  && chown -R kainazi:kainazi /var/lib/kainazi /app
WORKDIR /app
COPY --from=build /workspace/app.jar /app/app.jar
USER kainazi
ENV SERVER_PORT=8081 \
    SERVER_SHUTDOWN=graceful \
    SPRING_PROFILES_ACTIVE=prod \
    KAINAZI_SHIPPING_STORAGE=/var/lib/kainazi/shipping-labels
EXPOSE 8081
VOLUME ["/var/lib/kainazi/shipping-labels"]
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
  CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/${SERVER_PORT:-8081} && printf 'GET /actuator/health/liveness HTTP/1.1\\r\\nHost: localhost\\r\\nConnection: close\\r\\n\\r\\n' >&3 && cat <&3 | head -1 | grep -q '200'"]
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

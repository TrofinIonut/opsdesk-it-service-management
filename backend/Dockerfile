# ----- Build stage -----
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
# Cache dependencies first
COPY pom.xml .
RUN mvn -B -e -ntp dependency:go-offline
COPY src ./src
RUN mvn -B -e -ntp -DskipTests package

# ----- Runtime stage -----
FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
RUN useradd -r -u 1001 opsdesk
COPY --from=build /workspace/target/opsdesk-backend-*.jar /app/app.jar
USER opsdesk
EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
HEALTHCHECK --interval=20s --timeout=5s --start-period=40s --retries=8 \
  CMD wget -qO- http://localhost:8080/actuator/health | grep -q '"status":"UP"' || exit 1
ENTRYPOINT ["sh","-c","java $JAVA_OPTS -jar /app/app.jar"]

# build stage: compile the application with Maven and Java 21
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /source
COPY pom.xml .
COPY src ./src
RUN mvn -B -q package -DskipTests

# runtime stage: use Java 21 runtime image
FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=build /source/target/balance-service-1.0.0.jar app.jar

# Run as non-root user (user 1000 is the default Maven user in the build image)
USER 1000:1000

# Expose the application port
EXPOSE 8080

# Run the application
ENTRYPOINT ["java", "-jar", "app.jar"]

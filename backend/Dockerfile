FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src/main src/main
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -DskipTests package
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/authdemo-backend-*.jar app.jar
COPY entrypoint.sh ./
USER 10001:10001
ENV SPRING_PROFILES_ACTIVE=prod
ENTRYPOINT ["sh","entrypoint.sh"]

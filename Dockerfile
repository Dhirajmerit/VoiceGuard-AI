FROM maven:3.9.11-eclipse-temurin-25 AS build
WORKDIR /app
COPY backend/pom.xml ./pom.xml
COPY backend/.mvn ./.mvn
COPY backend/mvnw ./mvnw
RUN chmod +x ./mvnw && ./mvnw -B dependency:go-offline
COPY backend/src ./src
RUN ./mvnw -B package -DskipTests

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

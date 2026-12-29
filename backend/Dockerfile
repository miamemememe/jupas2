FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml application.yml ./
COPY src ./src
RUN mvn -B -DskipTests clean package

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "java -Xms128m -Xmx320m -XX:+UseSerialGC -Dserver.port=${PORT:-8080} -jar app.jar"]

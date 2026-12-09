# Stage 1: Build JAR bằng Maven + Java 17
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app

COPY chosachsv/pom.xml ./pom.xml
RUN mvn -B dependency:go-offline

COPY chosachsv/src ./src
RUN mvn -B clean package -DskipTests

# Stage 2: Chạy ứng dụng gọn nhẹ dưới mức 512MB RAM (phù hợp Render/Koyeb Free)
FROM eclipse-temurin:17-jre
WORKDIR /app

COPY --from=build /app/target/*.jar app.jar

ENV PORT=8080
ENV JAVA_TOOL_OPTIONS="-Xmx350m -Xms128m -XX:+UseSerialGC"
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]

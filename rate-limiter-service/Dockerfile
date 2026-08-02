FROM gradle:9.5.1-jdk21

WORKDIR /app

COPY . .

RUN chmod +x gradlew

RUN ./gradlew :rate-limiter-service:bootJar

FROM amazoncorretto:21-alpine

WORKDIR /app

COPY --from=0 /app/rate-limiter-service/build/libs/*.jar app.jar

ENTRYPOINT ["java","-jar","app.jar"]
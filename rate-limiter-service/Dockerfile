# syntax=docker/dockerfile:1
FROM gradle:9.5.1-jdk21

WORKDIR /app
COPY . .

RUN --mount=type=cache,id=gradle-home,sharing=locked,target=/root/.gradle \
    gradle -g /root/.gradle :rate-limiter-service:bootJar --no-daemon

FROM amazoncorretto:21-alpine
WORKDIR /app
COPY --from=0 /app/rate-limiter-service/build/libs/*.jar app.jar
ENTRYPOINT ["java","-jar","app.jar"]
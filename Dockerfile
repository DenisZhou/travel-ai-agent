FROM maven:3.9-amazoncorretto-21 AS build

WORKDIR /app

COPY pom.xml .
COPY src ./src

RUN --mount=type=cache,target=/root/.m2 \
    mvn clean package -DskipTests -B


FROM amazoncorretto:21-alpine

WORKDIR /app

RUN sed -i 's/dl-cdn.alpinelinux.org/mirrors.aliyun.com/g' /etc/apk/repositories \
    && apk add --no-cache nodejs npm fontconfig tzdata

ENV TZ=Asia/Shanghai

COPY --from=build /app/target/yu-ai-agent-0.0.1-SNAPSHOT.jar /app/app.jar

RUN mkdir -p /app/tmp/pdf /app/tmp/file /app/tmp/download

EXPOSE 8123

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-Dfile.encoding=UTF-8", "-Duser.timezone=Asia/Shanghai", "-jar", "/app/app.jar", "--spring.profiles.active=prod"]

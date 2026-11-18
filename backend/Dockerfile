# 构建阶段：用 Maven 打包可执行 jar
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY src ./src
RUN mvn -B -q -DskipTests package

# 运行阶段：仅保留 JRE 与 jar
FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd -r -u 10001 app && mkdir -p /app/uploads && chown -R app:app /app

COPY --from=build /src/target/*.jar /app/app.jar
USER app

EXPOSE 8080
VOLUME ["/app/uploads"]

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]

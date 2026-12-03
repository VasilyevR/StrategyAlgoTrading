FROM maven:3.9-eclipse-temurin-25 AS build

ARG MODULE

WORKDIR /workspace
COPY . .

RUN case "$MODULE" in \
      portal-api|market-collector|trading-engine) ;; \
      *) echo "Unsupported MODULE: $MODULE" >&2; exit 1 ;; \
    esac \
    && mvn --batch-mode --no-transfer-progress -pl "$MODULE" -am -DskipTests package

FROM eclipse-temurin:25-jre-alpine AS runtime

RUN apk add --no-cache curl \
    && addgroup -S -g 10001 app \
    && adduser -S -D -H -u 10001 -G app app

ARG MODULE

WORKDIR /app
COPY --from=build --chown=10001:10001 /workspace/${MODULE}/target/*.jar /app/app.jar

USER 10001:10001
EXPOSE 8080 8081 8082
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

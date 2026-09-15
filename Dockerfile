############################
# 1. Build stage
############################
FROM maven:3.9.7-eclipse-temurin-21-jammy AS builder

WORKDIR /build

COPY pom.xml .
RUN mvn -B -DskipTests dependency:go-offline

COPY src ./src
RUN mvn -B -DskipTests clean package


############################
# 2. Runtime stage
############################
FROM eclipse-temurin:21-jre-jammy

WORKDIR /app

COPY --from=builder /build/target/*.jar /app/dynamic-endpoint-srv.jar

RUN mkdir -p /logs

EXPOSE 8706

ENV TZ=Asia/Bangkok

ENTRYPOINT ["java","-Dlogging.file.path=/logs","-jar","/app/dynamic-endpoint-srv.jar"]
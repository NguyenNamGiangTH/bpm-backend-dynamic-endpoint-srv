############################
# 1. Build stage           #
############################
FROM maven:3.9.7-eclipse-temurin-21-jammy AS builder

# Thư mục làm việc trong container
WORKDIR /build

# Copy trước POM để Maven cache layer dependency
COPY pom.xml .
RUN mvn -B -DskipTests dependency:go-offline

# Copy toàn bộ source và đóng gói
COPY src ./src
RUN mvn -B -DskipTests clean package

############################
# 2. Runtime stage         #
############################
FROM eclipse-temurin:21-jre-jammy

WORKDIR /app

# Lấy file JAR từ stage builder
# Nếu bạn đổi tên artifactId / version, chỉ cần sửa pattern *.jar
COPY --from=builder /build/target/*.jar dynamic-endpoint-srv.jar

EXPOSE 8706

# Ghi log ra thư mục /logs để bạn mount ra host
ENV LOG_DIR=/logs
ENTRYPOINT ["java", "-Dlogging.file.path=${LOG_DIR}", "-jar", "dynamic-endpoint-srv.jar"]

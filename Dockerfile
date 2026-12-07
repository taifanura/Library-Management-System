FROM eclipse-temurin:21-jdk

WORKDIR /app

COPY backend/ ./backend/
COPY frontend/ ./frontend/
COPY lib/mysql-connector-j-26.10.0.jar ./lib/mysql-connector-j-26.10.0.jar

RUN javac --add-modules jdk.httpserver -cp "lib/mysql-connector-j-26.10.0.jar" -d backend backend/*.java

EXPOSE 10000

CMD ["java", "--add-modules", "jdk.httpserver", "-cp", "backend:lib/mysql-connector-j-26.10.0.jar", "Server"]
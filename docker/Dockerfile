# --- Stage 1: build the server with Maven -------------------------------------------------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
# poms first (all modules are declared in the parent pom), then sources
COPY pom.xml .
COPY common/pom.xml common/
COPY server/pom.xml server/
COPY client-core/pom.xml client-core/
COPY client-gui/pom.xml client-gui/
COPY common/src common/src
COPY server/src server/src
RUN mvn -q -B -pl server -am -DskipTests package

# --- Stage 2: small runtime image ---------------------------------------------------------
FROM eclipse-temurin:17-jre
WORKDIR /opt/nabdh
COPY --from=build /app/server/target/server-1.0.0.jar server.jar
COPY --from=build /app/server/target/lib lib
COPY docker/entrypoint.sh entrypoint.sh
RUN chmod +x entrypoint.sh

# 1099 RMI registry, 1100 RMI objects, 61616 JMS broker, 5000 operator room (TLS), 9876 UDP heartbeats
EXPOSE 1099 1100 61616 5000 9876/udp
ENV NABDH_HOST=localhost
ENTRYPOINT ["./entrypoint.sh"]

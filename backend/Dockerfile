FROM node:22-bookworm-slim@sha256:be979e5523c76fa4d5ca4ebd3099078f220aa47ec39c48ad5b5df9314debd6eb AS frontend
WORKDIR /web
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --include=dev
COPY frontend/ ./
COPY mobile/app.json /mobile/app.json
ENV VITE_API_BASE_URL=/api/v1
RUN npm run build

FROM maven:3.9.9-eclipse-temurin-21@sha256:3a4ab3276a087bf276f79cae96b1af04f53731bec53fb2e651aca79e4b10211e AS build
WORKDIR /app
COPY backend/pom.xml .
COPY backend/src ./src
COPY --from=frontend /web/dist ./src/main/resources/static
RUN mvn -B package

FROM eclipse-temurin:21-jre@sha256:d77e090ae1f6970c047b443c6f0a6c1358b0426d44432bb5a7753408cd43de0d
WORKDIR /app
COPY --from=build /app/target/*-exec.jar /app/app.jar
RUN groupadd --system flexirides && useradd --system --gid flexirides --no-create-home flexirides
USER flexirides:flexirides
EXPOSE 10000
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

# syntax=docker/dockerfile:1

# ---- Stage 1: build ----------------------------------------------------------
# Runs on the builder's own CPU ($BUILDPLATFORM): bytecode is the same on every
# architecture, so a multi-arch build compiles once instead of once per platform
# under slow emulation.
FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jdk AS build
WORKDIR /workspace

# Gradle wrapper and build scripts first: this layer only changes when the build does
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
COPY build-logic build-logic
COPY app/build.gradle.kts app/
COPY common/build.gradle.kts common/
COPY conversation/build.gradle.kts conversation/
COPY link/build.gradle.kts link/
COPY notification/build.gradle.kts notification/
COPY user/build.gradle.kts user/

# Sources last, so a code change doesn't invalidate the layers above
COPY app/src app/src
COPY common/src common/src
COPY conversation/src conversation/src
COPY link/src link/src
COPY notification/src notification/src
COPY user/src user/src

# The cache mount keeps downloaded dependencies between builds without baking them into a layer.
# Tests run in CI and in `./gradlew build`, not in the image build.
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew :app:bootJar --no-daemon --console=plain

# Split the fat jar into layers ordered by how often they change
RUN cp app/build/libs/*.jar application.jar \
 && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# ---- Stage 2: runtime --------------------------------------------------------
# Built per target platform (arm64 for the VM, amd64 if ever needed)
FROM eclipse-temurin:25-jre
WORKDIR /application

RUN groupadd --system flowlist && useradd --system --gid flowlist --no-create-home flowlist

# Least to most frequently changed: a code-only change re-ships just the last layer
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

USER flowlist

# Size the heap from the container's memory limit (default would be only 25%)
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"

# Git commit this image was built from, shown in /actuator/info. Kept near the end:
# it changes on every commit and would invalidate the cached layers below it.
ARG APP_REVISION=dev
ENV APP_REVISION=$APP_REVISION

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "application.jar"]

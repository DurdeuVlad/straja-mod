#!/usr/bin/env bash
# Runs a Gradle invocation up to 4 times, 60s apart. Used only for the
# dependency-resolving warm-up step: maven.neoforged.net (which serves the
# Forge/MCP toolchain for ModDevGradle) and the Create mirrors return
# short-lived 502s, and one bad response must not fail a release.
# Maven Central answers 429 to shared runners for longer than the retries
# last, so after a failure it is read through a mirror. The mirror stays on
# for the later steps of the job: Gradle caches dependencies per repository.
# Real build or test failures happen in the next, non-retried step.
set -u
for attempt in 1 2 3 4; do
  ./gradlew "$@" && exit 0
  echo "::warning::gradle $* failed (attempt $attempt of 4), retrying in 60s"
  init_dir="${GRADLE_USER_HOME:-$HOME/.gradle}/init.d"
  mkdir -p "$init_dir"
  cp "$(dirname "$0")/central-mirror.gradle" "$init_dir/"
  sleep 60
done
exit 1

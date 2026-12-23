#!/usr/bin/env bash
# Clean-regenerate all Gradle dependency lockfiles.
#
# Deletes existing lockfiles, forces remote metadata refresh, and rewrites the
# locks from every configuration the build tasks actually resolve.
# Run this after changing versions in gradle/libs.versions.toml.
set -euo pipefail

cd "$(dirname "$0")/.."

rm -f androidApp/gradle.lockfile \
      shared/gradle.lockfile \
      settings-gradle.lockfile

./gradlew \
  :androidApp:assembleDebug \
  :androidApp:assembleRelease \
  :shared:testAndroidHostTest \
  :shared:compileKotlinIosArm64 \
  :shared:compileKotlinIosSimulatorArm64 \
  --rerun-tasks \
  --write-locks \
  --refresh-dependencies \
  "$@"

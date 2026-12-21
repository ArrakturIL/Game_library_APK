#!/usr/bin/env bash
# matc comes from the official Filament release pinned by android/app/build.gradle.kts.
set -euo pipefail
cd -- "$(dirname -- "$0")/../.."
matc=${MATC:-matc}
[[ "$("$matc" --version)" == 75 ]] || { printf '%s\n' 'Expected Filament material format 75.' >&2; exit 1; }
"$matc" -p mobile -a opengl -a vulkan \
  -o android/app/src/main/assets/scene/home_felt_shadow.filamat \
  android/tools/materials/home_felt_shadow.mat

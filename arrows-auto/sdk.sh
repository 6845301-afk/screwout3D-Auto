#!/usr/bin/env bash
set -euo pipefail
root=${ARROWS_SDK:-/workspace/sdk}
mkdir -p "$root"
cd "$root"
install_archive() {
  if [[ ! -f $1 ]]; then
    curl -fLsS --retry 2 "https://dl.google.com/android/repository/$1" -o "$1.part"
    echo "$2  $1.part" | sha256sum -c -
    mv "$1.part" "$1"
  fi
  echo "$2  $1" | sha256sum -c -
  unzip -qo "$1"
}
install_archive build-tools_r35_linux.zip bd3a4966912eb8b30ed0d00b0cda6b6543b949d5ffe00bea54c04c81e1561d88
install_archive platform-35_r02.zip 0988cacad01b38a18a47bac14a0695f246bc76c1b06c0eeb8eb0dc825ab0c8e0
if [[ ! -f ecj.jar ]]; then
  curl -fsSL https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.39.0/ecj-3.39.0.jar -o ecj.jar
fi
echo '01f5a92ac19bb2b3bf85e295a68f2c73c264369109158b566ce9b490af982948  ecj.jar' | sha256sum -c -

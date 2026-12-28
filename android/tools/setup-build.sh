#!/usr/bin/env bash
set -euo pipefail

project_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
build_home=${LUNA_BUILD_HOME:-"$project_dir/.build"}
download_dir="$build_home/downloads"

if [ "$(uname -m)" != "x86_64" ]; then
    printf 'Dieses Setup unterstützt derzeit Linux x86_64.\n' >&2
    exit 2
fi

if [ "${LUNA_ACCEPT_ANDROID_LICENSES:-}" != "yes" ]; then
    printf 'Bitte lies die Android-SDK-Lizenzbedingungen unter https://developer.android.com/studio/terms.\n' >&2
    printf 'Danach erneut mit LUNA_ACCEPT_ANDROID_LICENSES=yes starten.\n' >&2
    exit 2
fi

for command in curl unzip tar sha256sum; do
    command -v "$command" >/dev/null
done

mkdir -p "$download_dir"

download() {
    local name=$1
    local url=$2
    local expected=$3
    local target="$download_dir/$name"
    if [ -f "$target" ] && printf '%s  %s\n' "$expected" "$target" | sha256sum -c --status; then
        return
    fi
    curl -fL --retry 2 --connect-timeout 20 "$url" -o "$target.tmp"
    printf '%s  %s\n' "$expected" "$target.tmp" | sha256sum -c --status
    mv "$target.tmp" "$target"
    printf 'Geprüft: %s\n' "$name"
}

download 'jdk17.tar.gz' 'https://github.com/adoptium/temurin17-binaries/releases/download/jdk-17.0.21.1%2B2/OpenJDK17U-jdk_x64_linux_hotspot_17.0.21.1_2.tar.gz' '0b0ac5eab6db6abaec68c9913bcddb31321e5da411c45073d520d9c125e6f7b4'
download 'gradle-8.9-bin.zip' 'https://services.gradle.org/distributions/gradle-8.9-bin.zip' 'd725d707bfabd4dfdc958c624003b3c80accc03f7037b5122c4b1d0ef15cecab'
download 'commandlinetools.zip' 'https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip' '2d2d50857e4eb553af5a6dc3ad507a17adf43d115264b1afc116f95c92e5e258'
download 'platform-35_r02.zip' 'https://dl.google.com/android/repository/platform-35_r02.zip' '0988cacad01b38a18a47bac14a0695f246bc76c1b06c0eeb8eb0dc825ab0c8e0'
download 'build-tools_r35_linux.zip' 'https://dl.google.com/android/repository/build-tools_r35_linux.zip' 'bd3a4966912eb8b30ed0d00b0cda6b6543b949d5ffe00bea54c04c81e1561d88'
download 'platform-tools_r37.0.4-linux.zip' 'https://dl.google.com/android/repository/platform-tools_r37.0.4-linux.zip' 'dc3b78d8707b2163a510bc6a4715315e7735df71282d5112544fceeb96ad9ec8'

rm -rf "$build_home/jdk" "$build_home/gradle-8.9" "$build_home/sdk" "$build_home/extract"
mkdir -p "$build_home/jdk" "$build_home/sdk/platforms" "$build_home/sdk/build-tools" "$build_home/sdk/cmdline-tools" "$build_home/extract/platform" "$build_home/extract/build-tools"

tar -xzf "$download_dir/jdk17.tar.gz" -C "$build_home/jdk" --strip-components=1
unzip -q "$download_dir/gradle-8.9-bin.zip" -d "$build_home"
unzip -q "$download_dir/commandlinetools.zip" -d "$build_home/sdk/cmdline-tools"
mv "$build_home/sdk/cmdline-tools/cmdline-tools" "$build_home/sdk/cmdline-tools/latest"
unzip -q "$download_dir/platform-35_r02.zip" -d "$build_home/extract/platform"
unzip -q "$download_dir/build-tools_r35_linux.zip" -d "$build_home/extract/build-tools"
unzip -q "$download_dir/platform-tools_r37.0.4-linux.zip" -d "$build_home/sdk"
mv "$build_home/extract/platform/android-35" "$build_home/sdk/platforms/android-35"
mv "$build_home/extract/build-tools/android-15" "$build_home/sdk/build-tools/35.0.0"
rm -rf "$build_home/extract"

printf 'sdk.dir=%s\n' "$build_home/sdk" > "$project_dir/local.properties"
printf 'JAVA_HOME=%s\nANDROID_HOME=%s\n' "$build_home/jdk" "$build_home/sdk" > "$project_dir/tools/build-env.sh"

export JAVA_HOME="$build_home/jdk"
export ANDROID_HOME="$build_home/sdk"
export PATH="$JAVA_HOME/bin:$build_home/gradle-8.9/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"

set +o pipefail
yes | sdkmanager --licenses
license_status=${PIPESTATUS[1]}
set -o pipefail
if [ "$license_status" -ne 0 ]; then
    exit "$license_status"
fi

java -version
gradle --version
"$ANDROID_HOME/build-tools/35.0.0/aapt2" version
"$ANDROID_HOME/platform-tools/adb" version

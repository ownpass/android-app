#!/bin/sh
# Builds, tests and signs the app inside Docker. The APK ends up in dist/ownpass.apk.
set -eu

cd "$(dirname "$0")"
image=ownpass-android-build

docker build -t "$image" .
mkdir -p .cache/home keystore dist

run() {
    docker run --rm --user "$(id -u):$(id -g)" \
        -e HOME=/app/.cache/home \
        -e GRADLE_USER_HOME=/app/.cache/gradle \
        -e VERSION_CODE -e VERSION_NAME \
        -v "$PWD:/app" -v "$PWD/../docs:/docs:ro" "$image" "$@"
}

# Android only installs an update that is signed with the same key, so keep this folder.
if [ ! -f keystore/release.jks ]; then
    head -c 24 /dev/urandom | base64 | tr -d '/+=' > keystore/password
    chmod 600 keystore/password
    run sh -c 'keytool -genkeypair -keystore keystore/release.jks -alias ownpass \
        -storepass "$(cat keystore/password)" -keypass "$(cat keystore/password)" \
        -keyalg RSA -keysize 4096 -validity 10000 -dname CN=OwnPass'
    chmod 600 keystore/release.jks
fi

run gradle --no-daemon testDebugUnitTest lintRelease assembleRelease
cp app/build/outputs/apk/release/app-release.apk dist/ownpass.apk
echo "Built dist/ownpass.apk"

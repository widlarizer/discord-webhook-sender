# Webhook Sender

Save named webhooks, pick one, type a message, press Send. The app POSTs
`{"text": "...", "content": "..."}` as JSON to the selected URL (works with Slack,
Discord, and most generic webhook receivers). Only https:// URLs are accepted.

## Build

Open this folder in Android Studio, or from a terminal (JDK 17+ and the Android SDK installed):

    ./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk

## Release signing (one time)

    keytool -genkeypair -v -keystore ~/keys/webhook-release.jks -alias release \
            -keyalg RSA -keysize 4096 -validity 10000

Then add to `~/.gradle/gradle.properties` (NOT this project's gradle.properties):

    RELEASE_STORE_FILE=/home/you/keys/webhook-release.jks
    RELEASE_STORE_PASSWORD=...
    RELEASE_KEY_ALIAS=release
    RELEASE_KEY_PASSWORD=...

    ./gradlew bundleRelease        # app/build/outputs/bundle/release/app-release.aab (Google Play)
    ./gradlew assembleRelease      # app/build/outputs/apk/release/app-release.apk  (sideloading)

Back up the keystore: losing it means you can never update the app.
For Google Play you'll also need a privacy policy URL and a Data safety form
(the app sends user-entered text to user-configured servers; it collects nothing itself).

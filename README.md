# Osada DTF

Isometric settlement-building game for Android: an island in the clouds, buildings paid for with movement points and resources, towers that clear the clouds.

- `game/` – the whole game as an Android library (Kotlin, Compose HUD, OpenGL ES 3 renderer). Built so the DTF Math app can include it later.
- `app/` – a small launcher app for testing.
- `web/` – the same game in the browser (WebGL2, same shaders). Run `web/start.cmd` and open http://127.0.0.1:8790.

Build the APK: `./gradlew :app:assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`.

# Mono Music (by Milton Dey)

Minimal Android music app: Audius + Jamendo streaming, search, favorites, playlists,
equalizer, lyrics (LRCLIB), sleep timer, home screen widget.

## Build the APK (easiest: GitHub Actions, no installs)
1. Create a new GitHub repo and upload everything in this folder (keep the .github folder).
2. Open the repo > Actions tab > "Build APK" > it runs automatically (or press "Run workflow").
3. When it turns green, open the run > Artifacts > download MonoMusic-APK > unzip > app-debug.apk.
4. Send the APK to your phone and install it (allow "Install unknown apps").

## Or build with Android Studio
Open this folder in Android Studio, wait for Gradle sync, then Build > Build APK(s).

## Jamendo (optional)
Get a free client ID at developer.jamendo.com and paste it into app/src/main/java/com/miltondey/mono/Api.kt
(JAMENDO_CLIENT_ID). Without it, the app uses Audius only.

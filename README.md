# claude-Test – „Mein erster Test“

Kleine Android-Test-App in **Kotlin** mit **Jetpack Compose (Material 3)**.

## Funktionen
1. Großer Zähler mit den Buttons **+1**, **-1** und **Zurücksetzen**.
2. Button **„Zufallsfarbe & Gruß“**: wechselt die Kartenfarbe mit sanfter Animation und zeigt einen zufälligen motivierenden Spruch.
3. Textfeld mit Live-Vorschau des eingetippten Texts.

## Bauen
```bash
./gradlew assembleDebug
```
Die APK liegt danach unter `app/build/outputs/apk/debug/app-debug.apk`.

## CI
Der Workflow `.github/workflows/build-apk.yml` baut bei jedem Push auf `main` und bei Pull Requests
die Debug-APK und lädt sie als Artifact **app-debug** hoch (Actions → Run → Artifacts).

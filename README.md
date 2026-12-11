# claude-Test – „Mein erster Test“

[![APK herunterladen](https://img.shields.io/badge/APK-herunterladen-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/woller70/claude-Test/releases/latest/download/mein-erster-test.apk)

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

Bei jedem Push auf `main` wird die APK zusätzlich als **GitHub Release** veröffentlicht.
Der Button oben verlinkt immer auf die neueste Version:
`https://github.com/woller70/claude-Test/releases/latest/download/mein-erster-test.apk`
(direkter Download, ohne GitHub-Login – auf dem Handy öffnen und installieren).

# Hinweise für Claude

## APK-Download-Link (immer!)
Bei **jeder** App, die in diesem Repo erstellt oder geändert wird, gehört zum Abschluss
in den Chat ein **direkter Download-Link zur APK**:

1. Änderungen pushen und den Workflow `.github/workflows/build-apk.yml` starten
   (Push auf `main` oder manuell:
   `gh api -X POST repos/woller70/claude-test/actions/workflows/build-apk.yml/dispatches -f ref=<branch>`).
2. Warten, bis das GitHub Release mit der APK existiert
   (`gh api repos/woller70/claude-test/releases --jq '.[0].assets[0].browser_download_url'`).
3. Den Link im Chat als klickbaren Download-Link ausgeben, z. B.:
   **[📥 APK herunterladen](https://github.com/woller70/claude-Test/releases/latest/download/mein-erster-test.apk)**

Für neue Apps mit eigenem Workflow/APK-Namen den Link entsprechend anpassen.

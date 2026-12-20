# Einkaufszettel

Selbst gehostete Einkaufslisten-App als Ersatz für Bring!: ein Server im Docker-Container, eine Web-Oberfläche für Benutzer und Administration und eine Android-App (Kotlin, Jetpack Compose, Material 3).

## Funktionen

- Mehrere Einkaufslisten pro Benutzer, Artikel als Kacheln mit passenden Symbolen
- Antippen hakt ab, erneutes Antippen unter „Zuletzt gekauft“ setzt den Artikel wieder auf die Liste
- Menge/Info pro Artikel (z. B. „2 Liter“), Vorschläge beim Tippen
- Listen teilen: Benutzer laden sich gegenseitig per Benutzername ein, Einladungen annehmen oder ablehnen, Mitglieder entfernen, Liste verlassen
- Live-Synchronisation über WebSocket: Änderungen erscheinen sofort bei allen Mitgliedern (Web und App)
- Administration im Browser: Statistiken, Benutzer anlegen, sperren, löschen, Passwort zurücksetzen, Adminrechte vergeben, Selbstregistrierung ein/aus, Name der Instanz
- Eine Datei als Datenbank (SQLite), keine weiteren Dienste nötig
- Dunkler Modus in Web und App, die App nutzt unter Android 12+ die Systemfarben

## Server starten (Docker)

```bash
git clone <dein-repo> einkaufszettel && cd einkaufszettel
docker compose up -d --build
```

Danach läuft die Web-Oberfläche auf `http://<server-ip>:8080`. **Der erste Benutzer, der sich registriert, wird automatisch Administrator.** Alternativ legst du das Admin-Konto über `ADMIN_USERNAME` und `ADMIN_PASSWORD` in der `docker-compose.yml` an.

Die Daten liegen in `./data/einkaufszettel.db`. Für ein Backup reicht es, diese Datei zu kopieren (am besten bei gestopptem Container).

### Einstellungen (Umgebungsvariablen)

| Variable | Standard | Bedeutung |
|---|---|---|
| `PORT` | `8080` | Port im Container |
| `DB_PATH` | `/data/einkaufszettel.db` | Pfad der Datenbank |
| `INSTANCE_NAME` | `Einkaufszettel` | Angezeigter Name |
| `ADMIN_USERNAME` / `ADMIN_PASSWORD` | – | Legt beim Start ein Admin-Konto an, falls es noch nicht existiert |
| `REGISTRATION_OPEN` | – | `true`/`false` überschreibt beim Start die Einstellung aus dem Admin-Bereich |
| `TRUST_PROXY` | `false` | Hinter einem Reverse Proxy auf `true` setzen |

### Von unterwegs erreichbar machen (HTTPS)

Für die Nutzung außerhalb des Heimnetzes gehört ein Reverse Proxy mit HTTPS davor. Beispiel mit Caddy:

```
einkauf.example.de {
    reverse_proxy einkaufszettel:8080
}
```

WebSockets (`/api/ws`) werden von Caddy automatisch durchgereicht. Bei nginx brauchst du zusätzlich `proxy_set_header Upgrade $http_upgrade;` und `proxy_set_header Connection "upgrade";`.

## Android-App

Quellcode in `android/`. Beim ersten Start gibst du die Server-Adresse ein (z. B. `http://192.168.1.10:8080` im Heimnetz oder `https://einkauf.example.de`), dann Benutzername und Passwort. Konten lassen sich auch direkt in der App registrieren, wenn die Registrierung offen ist.

Bedienung: Artikel antippen = gekauft, lange drücken = bearbeiten oder löschen, oben rechts über das Personen-Symbol teilen.

### APK bauen

**Mit GitHub Actions (empfohlen):** Repository auf GitHub hochladen. Der Workflow `.github/workflows/build.yml` testet den Server, baut das Docker-Image nach `ghcr.io/<name>/einkaufszettel` und die APK (unter „Actions“ → Lauf → Artefakt `einkaufszettel-apk`). Bei einem Tag wie `v1.0.0` wird die APK zusätzlich als Release veröffentlicht.

Damit Updates der App sich über die alte Version installieren lassen, braucht es einen festen Signaturschlüssel. Einmalig erzeugen:

```bash
keytool -genkey -v -keystore release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias einkaufszettel
base64 -w0 release.jks   # Ausgabe als Secret speichern
```

und als Repository-Secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` hinterlegen. Ohne diese Secrets wird mit einem Debug-Schlüssel signiert (funktioniert, aber Updates erfordern dann eine Neuinstallation).

**Lokal:** Ordner `android/` in Android Studio öffnen und „Run“ drücken, oder `./gradlew assembleDebug`.

## Entwicklung

```bash
cd server
npm install
npm start          # http://localhost:8080
npm test           # API-Tests
```

Voraussetzung: Node.js 22.13 oder neuer (nutzt das eingebaute `node:sqlite`, daher keine nativen Abhängigkeiten).

## API (Kurzüberblick)

Alle Endpunkte unter `/api`, Anmeldung mit `Authorization: Bearer <token>`.

| Methode | Pfad | Zweck |
|---|---|---|
| POST | `/auth/register`, `/auth/login`, `/auth/logout` | Konto und Sitzung |
| GET/PATCH/DELETE | `/me` | Profil, Passwort, Konto löschen |
| GET/POST | `/lists` | Listen anzeigen/anlegen |
| GET/PATCH/DELETE | `/lists/:id` | Liste mit Artikeln, umbenennen, löschen |
| POST | `/lists/:id/leave`, `/lists/:id/clear-checked` | Verlassen, „Zuletzt gekauft“ leeren |
| DELETE | `/lists/:id/members/:userId` | Mitglied entfernen |
| GET/POST/DELETE | `/lists/:id/invitations[/:invId]` | Einladungen der Liste |
| GET | `/invitations` | Eigene offene Einladungen |
| POST | `/invitations/:id/accept`, `/invitations/:id/decline` | Einladung beantworten |
| POST | `/lists/:id/items` | Artikel hinzufügen (vorhandener Artikel wird reaktiviert) |
| PATCH/DELETE | `/items/:id` | Artikel ändern, abhaken, löschen |
| GET/POST/PATCH/DELETE | `/admin/users[/:id]`, `/admin/settings`, `/admin/stats` | Administration |
| WS | `/api/ws?token=…` | Live-Ereignisse (`list`, `lists`, `invitations`) |

# Einkaufszettel

Selbst gehostete Einkaufslisten-App als Ersatz für Bring!: ein Server im Docker-Container, eine Web-Oberfläche für Benutzer und Administration und eine Android-App (Kotlin, Jetpack Compose, Material 3).

## Funktionen

- Mehrere Einkaufslisten pro Benutzer, Artikel als Kacheln mit passenden Symbolen
- Antippen hakt ab, erneutes Antippen unter „Zuletzt gekauft“ setzt den Artikel wieder auf die Liste
- Menge/Info pro Artikel (z. B. „2 Liter“), Vorschläge beim Tippen aus einem Schweizer Katalog (Rüebli, Gipfeli, Zopf, Cervelat, Halbrahm, Abfallsäcke …)
- Über 150 eigene, flache Artikelbilder (inkl. Varianten wie Fusilli, Hörnli, Penne, Ruchbrot, Kalbsbratwurst, Mozzarella, Entrecôte, Kotelett, Voressen, Pouletbrust) (SVG), identisch in Web und App; erkannt werden auch Varianten wie „Vollmilch“ oder „Pouletbrust“
- Listen teilen: Benutzer laden sich gegenseitig per Benutzername ein, Einladungen annehmen oder ablehnen, Mitglieder entfernen, Liste verlassen
- Live-Synchronisation über WebSocket: Änderungen erscheinen sofort bei allen Mitgliedern (Web und App)
- Administration im Browser: Statistiken, Benutzer anlegen, sperren, löschen, Passwort zurücksetzen, Adminrechte vergeben, Selbstregistrierung ein/aus, Name der Instanz
- Eine Datei als Datenbank (SQLite), keine weiteren Dienste nötig
- Dark-Mode in Web und App: wählbar zwischen System, Hell und Dunkel (Konto-Seite bzw. Anmeldeseite), die App nutzt unter Android 12+ die Systemfarben

## Server starten (Docker)

**Mit Portainer:** *Stacks → Add stack → Repository*, die Repository-URL eintragen (bei einem privaten Repo zusätzlich „Authentication“ mit deinem GitHub-Benutzernamen und einem Personal Access Token mit Leserecht), Compose-Pfad `docker-compose.yml`, dann „Deploy the stack“. Portainer baut das Image direkt aus dem Repo. Mit „Automatic updates“ zieht Portainer neue Versionen selbst nach.

**Per Kommandozeile:**

```bash
git clone https://github.com/<name>/einkaufszettel.git && cd einkaufszettel
docker compose up -d --build
```

Danach läuft die Web-Oberfläche auf dem Server selbst unter `http://127.0.0.1:28100`. Der Port ist im Standard nur lokal gebunden, damit der Dienst nicht unverschlüsselt im Netz steht: Stell nginx mit HTTPS davor (siehe unten), oder setze `HOST_BIND=0.0.0.0`, wenn du ihn im Heimnetz direkt über `http://<server-ip>:28100` erreichen willst. **Der erste Benutzer, der sich registriert, wird automatisch Administrator.** Danach ist die Selbstregistrierung geschlossen: Weitere Konten legst du im Admin-Bereich an, oder du schaltest dort «Jeder darf sich selbst registrieren» ein. Alternativ legst du das Admin-Konto über `ADMIN_USERNAME` und `ADMIN_PASSWORD` in der `docker-compose.yml` an.

Die Daten liegen im Docker-Volume `einkaufszettel-data` (Datei `einkaufszettel.db`). Backup: `docker run --rm -v einkaufszettel_einkaufszettel-data:/data -v "$PWD":/backup alpine tar czf /backup/einkaufszettel-backup.tgz -C /data .` (der Volume-Name hat den Stack-Namen als Präfix, `docker volume ls` zeigt ihn).

### Einstellungen (Umgebungsvariablen)

Alle Werte der `docker-compose.yml` lassen sich über Umgebungsvariablen setzen: in Portainer unter *Environment variables* (oder „Load variables from .env file“ mit der Vorlage [`.env.example`](.env.example)), auf der Kommandozeile über eine `.env`-Datei neben der Compose-Datei.

| Variable | Standard | Bedeutung |
|---|---|---|
| `DOCKER_NETWORK` | `einkaufszettel` | Name des Docker-Netzwerks, z. B. das Netz deines nginx |
| `DOCKER_NETWORK_EXTERNAL` | `false` | `true` = bestehendes Netzwerk verwenden, `false` = Netzwerk wird angelegt |
| `HOST_PORT` | `28100` | Port auf dem Host |
| `HOST_BIND` | `127.0.0.1` | Adresse, an die der Port gebunden wird. `127.0.0.1` = nur vom Host selbst erreichbar (nginx auf demselben Host). `0.0.0.0` = im ganzen Netz erreichbar, ohne HTTPS und an nginx vorbei |
| `CONTAINER_NAME` | `einkaufszettel` | Name des Containers (auch Hostname im Docker-Netz) |
| `INSTANCE_NAME` | `Einkaufszettel` | Angezeigter Name |
| `ADMIN_USERNAME` / `ADMIN_PASSWORD` | – | Legt beim Start ein Admin-Konto an, falls es noch nicht existiert (Passwort mind. 12 Zeichen). Ein vorhandenes Konto mit diesem Namen wird nicht verändert und nicht zum Admin gemacht |
| `REGISTRATION_OPEN` | – | Leer = Selbstregistrierung ist aus und im Admin-Bereich umschaltbar. `true`/`false` erzwingt die Einstellung bei jedem Start |
| `TRUST_PROXY` | `loopback, docker` | Adressen, von denen ein Reverse Proxy zugreifen darf. Nur der direkt verbundene Proxy zählt: Von ihm wird der letzte Eintrag in `X-Forwarded-For` als Client-IP übernommen. `docker` steht für die Netze dieses Containers und passt, wenn nginx auf demselben Host oder im selben Docker-Netz läuft. Läuft nginx auf einem anderen Gerät, trag dessen IP ein. `uniquelocal` (alle privaten Adressen) ist nicht empfohlen: Damit kann jedes Gerät im Heimnetz die Rate-Limits umgehen. `false`, wenn kein Proxy davor steht |
| `SESSION_TTL_DAYS` | `90` | Sitzungen verfallen nach so vielen Tagen ohne Nutzung |
| `SESSION_MAX_DAYS` | `365` | Spätestens so viele Tage nach der Anmeldung ist eine neue Anmeldung nötig |
| `RATE_LIMIT_PER_MINUTE` | `600` | Erlaubte API-Anfragen pro IP und Minute |
| `APP_UPDATE_REPO` | `eaglechlapf/einkaufszettel` | GitHub-Repo mit den App-Releases. Leer = kein Update-Hinweis in der App |
| `APP_UPDATE_TOKEN` | leer | Nur bei privatem Repo: Fine-grained Token, nur dieses Repo, Berechtigung *Contents: Read-only*. Bleibt auf dem Server |
| `FCM_GOOGLE_SERVICES` | leer | Push für das Android-Widget: Inhalt der `google-services.json` ([Anleitung](#push-für-das-widget-optional)) |
| `FCM_SERVICE_ACCOUNT` | leer | Push für das Android-Widget: Inhalt des Dienstkonto-Schlüssels. **Geheim** |
| `MEM_LIMIT` | `256m` | Speicherlimit des Containers |

Beispiel: Container ins bestehende Netz `nginx-net` hängen (der Port bleibt nur lokal gebunden):

```
DOCKER_NETWORK=nginx-net
DOCKER_NETWORK_EXTERNAL=true
```

nginx erreicht den Dienst dann im selben Netz über `http://einkaufszettel:28100`.

### Hinter nginx (HTTPS)

Für die Nutzung von unterwegs gehört nginx mit HTTPS davor. Wichtig sind die WebSocket-Header für die Live-Synchronisation (`/api/ws`):

```nginx
map $http_upgrade $connection_upgrade {
    default upgrade;
    ''      close;
}

server {
    listen 443 ssl;
    http2 on;
    server_name einkauf.example.de;

    ssl_certificate     /etc/letsencrypt/live/einkauf.example.de/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/einkauf.example.de/privkey.pem;
    ssl_protocols TLSv1.2 TLSv1.3;

    client_max_body_size 64k;

    location / {
        proxy_pass http://127.0.0.1:28100;      # oder http://einkaufszettel:28100 im selben Docker-Netz
        proxy_http_version 1.1;
        proxy_set_header Host              $host;
        proxy_set_header X-Real-IP         $remote_addr;
        proxy_set_header X-Forwarded-For   $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_set_header Upgrade           $http_upgrade;
        proxy_set_header Connection        $connection_upgrade;
        proxy_read_timeout 120s;            # WebSocket offen halten (Server pingt alle 30 s)
    }
}

server {
    listen 80;
    server_name einkauf.example.de;
    return 301 https://$host$request_uri;
}
```

Der Port ist im Standard an `127.0.0.1` gebunden, der Dienst ist also nur über nginx erreichbar. Mit `TRUST_PROXY` übernimmt der Server die echte Client-IP nur vom direkt verbundenen nginx, und zwar den Eintrag, den nginx selbst an `X-Forwarded-For` anhängt. Was ein Client in diesen Header schreibt, wird ignoriert (wichtig für die Rate-Limits). Stehen zwei Proxys hintereinander, muss nginx die echte Adresse über sein `real_ip`-Modul ermitteln. Die Sicherheits-Header (CSP, X-Frame-Options usw.) setzt der Server selbst, HSTS wird gesendet, sobald `X-Forwarded-Proto: https` ankommt.

## Sicherheit

**Container**
- Läuft als unprivilegierter Benutzer (UID 1000), nie als root
- Schreibgeschütztes Dateisystem (`read_only`), beschreibbar sind nur das Datenvolume `/data` (Rechte 700) und ein kleines `/tmp` ohne Ausführungsrechte
- Alle Linux-Capabilities entfernt (`cap_drop: ALL`), `no-new-privileges`
- Limits für Speicher (256 MB), CPU und Prozessanzahl, rotierende Logs
- Mehrstufiger Build, `npm ci --ignore-scripts`, npm/yarn/corepack sind im Laufzeit-Image entfernt, `apk upgrade` beim Bauen
- Code im Image gehört root und ist für den Dienst nicht veränderbar
- Die GitHub-Pipeline scannt das Image mit Trivy auf bekannte Schwachstellen. Trivy, das Basis-Image und alle Actions sind auf feste Versionen gepinnt, Dependabot hält sie aktuell

**Anwendung**
- Passwörter mit scrypt gehasht (N=2^14, r=8, p=5 nach OWASP), ältere Hashes werden bei der nächsten Anmeldung erneuert. Die Prüfung läuft im Hintergrund und blockiert andere Anfragen nicht
- Sehr häufige Passwörter und solche, die dem Benutzernamen entsprechen, werden abgelehnt
- Sitzungs-Tokens sind nur als SHA-256-Hash gespeichert
- Sitzungen verfallen nach 90 Tagen ohne Nutzung (`SESSION_TTL_DAYS`) und spätestens 365 Tage nach der Anmeldung (`SESSION_MAX_DAYS`). Passwortänderung meldet alle anderen Geräte ab, Sperren/Löschen trennt sofort
- Unter «Konto» zeigt die Web-Oberfläche alle angemeldeten Geräte, einzeln oder gesammelt abmeldbar
- Rate-Limits: allgemein 600 Anfragen/Minute pro IP, Anmeldung 30/Minute, Sperre nach 10 Fehlversuchen pro Benutzername und IP für 15 Minuten, 10 Registrierungen/Stunde pro IP. IPv6-Adressen zählen pro /64-Netz
- Zusätzlich Sperre nach 50 Fehlversuchen pro Benutzername in 15 Minuten, egal von wie vielen Adressen. Bestehende Sitzungen laufen dabei weiter
- Anmeldungen, Fehlversuche und Admin-Aktionen stehen als `[audit]`-Zeilen im Container-Log
- Pro Konto sind höchstens 20 Sitzungen möglich, eine weitere Anmeldung beendet die am längsten unbenutzte
- Dieselbe Sperre gilt für die Passwortabfrage bei «Passwort ändern» und «Konto löschen» (10 Fehlversuche pro Konto)
- Gleiche Antwortzeit bei unbekannten Benutzernamen (keine Konto-Erkennung über Timing)
- Strenge Content-Security-Policy ohne Inline-Skripte, Clickjacking-Schutz, `nosniff`, `no-referrer`, `Cache-Control: no-store` für die API
- WebSocket-Token im Header statt in der URL (taucht nicht in Proxy-Logs auf)
- Höchstens 10 Live-Verbindungen pro Benutzer, Abmelden und Passwortänderung trennen die zugehörigen Live-Verbindungen
- Einladungen eines Mitglieds verfallen, sobald es die Liste verlässt oder entfernt wird
- Größenlimits für Anfragen (32 KB) und WebSocket-Nachrichten, Obergrenzen für Listen, Artikel und offene Einladungen
- Jeder Zugriff wird serverseitig auf Listenmitgliedschaft geprüft; der letzte Admin kann nicht entfernt werden
- `ADMIN_PASSWORD` muss mindestens 12 Zeichen haben, `ADMIN_USERNAME` befördert kein bereits vorhandenes Konto
- Selbstregistrierung ist standardmässig geschlossen, nur das erste Konto (Administrator) lässt sich ohne Einladung anlegen

## Android-App

Quellcode in `android/`. Beim ersten Start gibst du die Server-Adresse ein (z. B. `https://einkauf.example.de`, oder `http://192.168.1.10:28100` im Heimnetz, wenn der Port mit `HOST_BIND=0.0.0.0` geöffnet ist; bei `http://` warnt die App, weil die Verbindung unverschlüsselt ist), dann Benutzername und Passwort. Konten lassen sich auch direkt in der App registrieren, wenn der Administrator die Registrierung geöffnet hat.

Bedienung: Artikel antippen = gekauft, lange drücken = bearbeiten oder löschen, oben rechts über das Personen-Symbol teilen.

### Heimnetz unter Android 17

Ab Android 17 darf eine App nur mit deiner Erlaubnis auf Adressen im Heimnetz zugreifen (z. B. `192.168.1.10`, aber auch ein Servername, der zu Hause auf eine solche Adresse zeigt). Die App erkennt das und fragt dann nach der Berechtigung «Geräte in der Nähe». Ohne sie erreichen App und Widget den Server im Heimnetz nicht. Führt die Adresse immer über das Internet oder über ein VPN, kommt keine Frage. Später ändern: Android-Einstellungen → Apps → Einkaufszettel → Berechtigungen.

### Home-Screen-Widget

Lange auf den Startbildschirm tippen → **Widgets** → **Einkaufszettel / Einkaufsliste** und das Widget platzieren. Danach die Liste auswählen. Das Widget zeigt die offenen Artikel mit Bild. Antippen hakt einen Artikel ab, der Titel öffnet die Liste in der App, ↻ lädt neu. Es aktualisiert sich nach Änderungen in der App sofort. Änderungen von anderen oder von der Website erscheinen auch bei geschlossener App nach etwa 5 Minuten, mit eingerichtetem Push meist innerhalb von Sekunden. Liegt das Handy länger unbenutzt da, kann Android das bis zur nächsten Benutzung aufschieben. Ohne Netz, z. B. direkt nach dem Einschalten, zeigt es die zuletzt geladene Liste und lädt nach, sobald das Netz da ist. Andere Liste wählen: Widget gedrückt halten → Einstellungen.

### Push für das Widget (optional)

Mit einem eigenen, kostenlosen Firebase-Projekt meldet der Server Änderungen sofort an die Handys. Google bekommt dabei nur das Signal «etwas hat sich geändert» und eine Geräte-ID, nie Listen oder Artikel. Die lädt das Widget direkt von deinem Server. Handys ohne Widget melden sich nicht bei Google an.

1. In der [Firebase-Konsole](https://console.firebase.google.com/) ein Projekt anlegen (Google Analytics wird nicht gebraucht).
2. Eine Android-App mit dem Paketnamen `net.eaglechlapf.einkaufszettel` hinzufügen und `google-services.json` herunterladen.
3. Ein eigenes Dienstkonto anlegen, das nur Nachrichten senden darf: in der [Google Cloud Console](https://console.cloud.google.com/iam-admin/serviceaccounts) dasselbe Projekt wählen, *Dienstkonto erstellen*, als einzige Rolle *Firebase Cloud Messaging API Admin* (`roles/firebasecloudmessaging.admin`) vergeben. Danach beim Konto unter *Schlüssel* einen neuen Schlüssel vom Typ JSON erstellen. Er ist geheim und gehört nie in ein Git-Repo. Der Schlüssel aus *Projekteinstellungen → Dienstkonten* in Firebase funktioniert auch, hat aber Zugriff auf das ganze Firebase-Projekt, Google [rät davon ab](https://firebase.google.com/docs/cloud-messaging/control-access).
4. In Portainer beim Stack `FCM_GOOGLE_SERVICES` auf den Inhalt der ersten und `FCM_SERVICE_ACCOUNT` auf den Inhalt der zweiten Datei setzen und den Stack neu starten. Macht das Einfügen Probleme, geht auch der Inhalt als Base64.
5. Im Container-Log steht danach «Push ist eingerichtet». Die App einmal öffnen, damit sich das Handy anmeldet.

Der Server muss `oauth2.googleapis.com` und `fcm.googleapis.com` erreichen, das Handy braucht die Google-Play-Dienste. Ohne Push bleibt die Abfrage alle 5 Minuten.

### App-Updates

Die App prüft beim Start über deinen Server, ob es ein neueres Release gibt, und zeigt dann einen Hinweis. «Installieren» lädt die APK über deinen Server und öffnet die Android-Installation (beim ersten Mal fragt Android, ob die App Updates installieren darf). Vorher prüft die App, ob die Datei denselben Paketnamen und dieselbe Signatur hat wie sie selbst. Bei öffentlichem Repo funktioniert das ohne Einstellung. Bei privatem Repo zusätzlich `APP_UPDATE_TOKEN` setzen: auf GitHub unter *Settings → Developer settings → Fine-grained tokens* einen Token nur für dieses Repo mit *Contents: Read-only* erstellen. Der Token wird nie an die App weitergegeben. In der App unter Konto lässt sich auch von Hand nach Updates suchen.

### APK bauen

**Mit GitHub Actions (empfohlen):** Repository auf GitHub hochladen. Der Workflow `.github/workflows/build.yml` testet den Server, baut das Docker-Image nach `ghcr.io/<name>/einkaufszettel` und die APK (unter „Actions“ → Lauf → Artefakt `einkaufszettel-apk`). Bei einem Tag wie `v1.0.0` oder einer neuen `versionName` auf `main` wird die APK zusätzlich als Release veröffentlicht.

Damit Updates der App sich über die alte Version installieren lassen, braucht es einen festen Signaturschlüssel. Einmalig erzeugen:

```bash
keytool -genkey -v -keystore release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias einkaufszettel
base64 -w0 release.jks   # Ausgabe als Secret speichern
```

und als Repository-Secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` hinterlegen. Ohne diese Secrets wird mit einem Debug-Schlüssel signiert (funktioniert, aber Updates erfordern dann eine Neuinstallation).

Der Schlüssel ist nur im letzten Job verfügbar, der keinen Code aus dem Repo oder aus Paketen ausführt. Builds von Pull Requests sind deshalb mit einem Wegwerf-Schlüssel signiert und lassen sich nicht über die installierte App installieren. Eine richtig signierte Testversion eines Branches baut *Actions → Build → Run workflow* (Artefakt `einkaufszettel-apk-signiert`).

**Lokal:** Ordner `android/` in Android Studio öffnen und „Run“ drücken, oder `./gradlew assembleDebug`.

## Entwicklung

```bash
cd server
npm install
npm start          # http://localhost:28100
npm test           # API-Tests
```

Voraussetzung: Node.js 22.13 oder neuer (nutzt das eingebaute `node:sqlite`, daher keine nativen Abhängigkeiten).

## Artikelbilder und Katalog

Alle Bilder und der Katalog stehen in `tools/icons/icons.py` und `tools/icons/build.py`. Nach einer Änderung:

```bash
python3 tools/icons/build.py
```

Das erzeugt `server/public/icons/*.svg`, `server/public/catalog.js`, die Android-Vektorgrafiken `android/app/src/main/res/drawable/item_*.xml` und `Catalog.kt`. Artikel ohne passendes Bild bekommen ein 🛒.

## API (Kurzüberblick)

Alle Endpunkte unter `/api`, Anmeldung mit `Authorization: Bearer <token>`.

| Methode | Pfad | Zweck |
|---|---|---|
| POST | `/auth/register`, `/auth/login`, `/auth/logout` | Konto und Sitzung |
| GET/PATCH/DELETE | `/me` | Profil, Passwort, Konto löschen |
| GET/DELETE | `/sessions`, `/sessions/:id`, `/sessions/others` | Angemeldete Geräte anzeigen und abmelden |
| GET/POST | `/lists` | Listen anzeigen/anlegen |
| GET/PATCH/DELETE | `/lists/:id` | Liste mit Artikeln, umbenennen, löschen |
| POST | `/lists/:id/leave`, `/lists/:id/clear-checked` | Verlassen, „Zuletzt gekauft“ leeren |
| DELETE | `/lists/:id/members/:userId` | Mitglied entfernen |
| GET/POST/DELETE | `/lists/:id/invitations[/:invId]` | Einladungen der Liste |
| GET/PUT/DELETE | `/push/config`, `/push/device` | Push-Signale für das Android-Widget |
| GET | `/invitations` | Eigene offene Einladungen |
| POST | `/invitations/:id/accept`, `/invitations/:id/decline` | Einladung beantworten |
| POST | `/lists/:id/items` | Artikel hinzufügen (vorhandener Artikel wird reaktiviert) |
| PATCH/DELETE | `/items/:id` | Artikel ändern, abhaken, löschen |
| GET/POST/PATCH/DELETE | `/admin/users[/:id]`, `/admin/settings`, `/admin/stats` | Administration |
| WS | `/api/ws` | Live-Ereignisse (`list`, `lists`, `invitations`), Token im Header `Sec-WebSocket-Protocol: einkaufszettel, <token>` |

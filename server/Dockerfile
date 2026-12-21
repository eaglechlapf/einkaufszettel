# Basis-Image mit festem Digest, Dependabot hebt ihn an (siehe .github/dependabot.yml)
# ---------- Abhängigkeiten installieren ----------
FROM node:26-alpine@sha256:5f34ae846dc28d3666d2929d94301a3cf79ca946c36f467525ee869dfb171e33 AS deps
WORKDIR /app
COPY package.json package-lock.json ./
# --ignore-scripts: keine Install-Skripte von Paketen ausführen
RUN npm ci --omit=dev --ignore-scripts --no-audit --no-fund

# ---------- Laufzeit-Image ----------
FROM node:26-alpine@sha256:5f34ae846dc28d3666d2929d94301a3cf79ca946c36f467525ee869dfb171e33
LABEL org.opencontainers.image.title="Einkaufszettel" \
      org.opencontainers.image.description="Selbst gehostete Einkaufslisten-App" \
      org.opencontainers.image.licenses="MIT"

# Sicherheitsupdates des Basis-Images einspielen, Paketmanager entfernen
# (npm, npx, corepack, yarn werden zur Laufzeit nicht gebraucht und vergrößern nur die Angriffsfläche)
RUN apk upgrade --no-cache \
 && rm -rf /usr/local/lib/node_modules/npm /usr/local/lib/node_modules/corepack \
           /usr/local/bin/npm /usr/local/bin/npx /usr/local/bin/corepack \
           /opt/yarn* /usr/local/bin/yarn /usr/local/bin/yarnpkg \
 && mkdir -p /data && chown 1000:1000 /data && chmod 700 /data

WORKDIR /app
ENV NODE_ENV=production \
    PORT=28100 \
    DB_PATH=/data/einkaufszettel.db

# Code gehört root und ist für den Dienst nur lesbar
COPY --from=deps --chown=root:root /app/node_modules ./node_modules
COPY --chown=root:root package.json ./
COPY --chown=root:root src ./src
COPY --chown=root:root public ./public

# als unprivilegierter Benutzer "node" (UID 1000) laufen
USER 1000:1000
VOLUME ["/data"]
EXPOSE 28100
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD ["node", "-e", "fetch('http://127.0.0.1:'+(process.env.PORT||28100)+'/api/health').then(r=>process.exit(r.ok?0:1)).catch(()=>process.exit(1))"]
CMD ["node", "--disable-warning=ExperimentalWarning", "--disallow-code-generation-from-strings", "src/index.js"]

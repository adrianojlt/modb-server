# MoDb Server

Backend API (Java 21, Spring Boot, Maven, Flyway, MariaDB) and web portal/backoffice (React, Vite, Tailwind) for MoDb on `https://modb.teixeiradas.ddns.net` (`/api`, `/portal`, `/link`).

## Users and privacy

- MoDb is for a small, restricted group of users. The admin may see their activity (what they watch, progress, devices).
- Do not raise privacy concerns or ask privacy questions about features that show user activity to the admin.

## Build and test

- Backend tests: `./mvnw test` (Windows: `./mvnw.cmd test`). Must pass before every commit.
- Frontend check and build (inside `frontend/`): `npm run lint` and `npm run build`.
- Apply `/java-coding-standards` when writing or reviewing Java code.

## Deploy and production rules

- A push to `master` runs Maven tests, pushes Docker images to GHCR, and deploys to `/opt/modb` on `hp`.
- Production shares `https://modb.teixeiradas.ddns.net` with the existing `modb` nginx container serving the website and APK updates (`/`, `/modb.apk`, `/version.json`, `/releases/*`). Never break or remove those routes or files.
- Never commit secrets or `.env` files.

## Companion repo (`modb`)

- Sibling repository: `../modb` (`adrianojlt/modb`), the Android and Android TV client consuming `/api`, `/portal`, and `/link`.
- Any change to shared contracts (auth endpoints, mobile deep-link redirects `modb://auth` and `modb-debug://auth`, TV Device Code Flow, user sync sections/payloads, or telemetry event ingestion) must be coordinated with `../modb`.
- Keep API changes backward-compatible with older installed APKs already on users' devices.
- Telemetry ingestion must remain usable without login (anonymous installs), and TV/Box auth must work without Google Play Services.

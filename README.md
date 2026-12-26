# MoDb Server

Backend API and web portal for MoDb, supporting user authentication, device linking, preference synchronization, telemetry ingestion, and backoffice administration.

## Tech Stack

- **Backend**: Java 21, Spring Boot 3.4, Spring Security, Spring Data JPA, Flyway
- **Database**: MariaDB 11 (production), H2 in-memory in MariaDB mode (tests)
- **Frontend**: React 18, Vite 6, React Router 6, Tailwind CSS v4 (served under `/portal/`)
- **Deployment**: Docker, Traefik, GitHub Container Registry (GHCR)

## Prerequisites

- Java 21+
- Node.js 20+
- MariaDB 11+ (for local backend runs)

## Quick Start

### 1. Database Setup

```sql
CREATE DATABASE modb CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'modb'@'localhost' IDENTIFIED BY 'modb';
GRANT ALL PRIVILEGES ON modb.* TO 'modb'@'localhost';
FLUSH PRIVILEGES;
```

### 2. Backend

Copy `.env.example` or export environment variables (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`), then run:

```bash
./mvnw spring-boot:run
```

Health check: `GET http://localhost:8080/api/health`

Run tests (uses H2 in-memory database with Flyway enabled):

```bash
./mvnw test
```

### 3. Frontend

```bash
cd frontend
npm install
npm run dev
```

Open: `http://localhost:5173/portal/`

Build for production:

```bash
npm run build
```

### 4. Shared development database (optional)

To use a `modb_dev` database on another machine instead of a local one, create `application-local.yml` in the repository root (ignored by Git):

```yaml
spring:
  datasource:
    url: jdbc:mariadb://<host>:3306/modb_dev
    username: modb_dev
    password: <password>
```

Run the backend with the `local` profile, which also creates the tables:

```bash
./mvnw spring-boot:run "-Dspring-boot.run.profiles=local"
```

Then load the backoffice test data. The script only runs on a database named `modb_dev`, and running it again replaces its own rows:

```bash
mariadb -h <host> -u modb_dev -p modb_dev < dev/seed.sql
```

Log in with `admin@example.com` / `modb1234` and open `http://localhost:5173/portal/admin`.

## Production Routing

Behind Traefik on `modb.teixeiradas.ddns.net`:

- `/api/*` -> `modb-be` (port 8080)
- `/portal/*` -> `modb-fe` SPA (port 80)
- `/link` -> redirects to `/portal/link` (preserving query parameters)

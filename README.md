# Family Wall

## Tech Stack

| Layer      | Technology                                                      |
|------------|-----------------------------------------------------------------|
| Backend    | Kotlin · Quarkus · Gradle                                       |
| Frontend   | Quarkus Qute (SSR) · Vanilla JS (fetch API) · Bootstrap 5 · SSE |
| Database   | MongoDB Atlas                                                   |
| Deployment | Docker Swarm · Traefik · Server                                    |
| Monitoring | Grafana Cloud (Prometheus metrics + Loki logs)                  |

## Features

- Personal focus planning with projects, goals, stages, and a configurable planning rhythm.
- Login, sessions, profile, CSRF protection, rate limiting, and admin user management.
- Reduced `/health` page with overall status, build version, database status, starter status, and scheduled jobs overview (detailed logs and metrics live in Grafana Cloud).

## Quick Start (Local Development)

**Prerequisites:** JDK 21+ and a MongoDB Atlas cluster.

1. **Initialize the project from template:**
   ```bash
   ./init-project.sh
   ```
   This interactive script will guide you through setting up your project name, slug, and base package.

2. Copy the required environment variables into a local `.env` file (see [arc42.md](docs/arc42/arc42.md) — *Deployment View* for the full list).
3. Start the application in dev mode with live reload:

```bash
./gradlew :application-quarkus:quarkusDev
```

## Slack system notifications

Set `SLACK_WEBHOOK_URL` (a Slack incoming webhook) to receive system events: application started/stopping with version, generated bootstrap
credentials, failed starters and failed scheduled jobs. It is optional; without it the application starts normally and sends nothing.

## Push notifications

Push notifications for the installed web app (iOS 16.4+) and desktop browsers are optional and need three environment variables:

| Variable                  | Content                                                                 |
|---------------------------|-------------------------------------------------------------------------|
| `APP_WEBPUSH_PUBLIC_KEY`  | VAPID public key, base64url encoded raw P-256 point (65 bytes)          |
| `APP_WEBPUSH_PRIVATE_KEY` | VAPID private key, base64url encoded raw P-256 scalar (32 bytes)        |
| `APP_WEBPUSH_SUBJECT`     | Contact of the operator for the push services: `mailto:` or `https:` URL |

Without them the application starts as usual and push notifications are disabled. Generate a key pair once, e.g. with `npx web-push generate-vapid-keys`
or with OpenSSL:

```bash
openssl ecparam -name prime256v1 -genkey -noout -out vapid.pem
# private key
openssl ec -in vapid.pem -outform DER 2>/dev/null | tail -c +8 | head -c 32 | base64 | tr -d '\n=' | tr '/+' '_-'
# public key
openssl ec -in vapid.pem -pubout -outform DER 2>/dev/null | tail -c 65 | base64 | tr -d '\n=' | tr '/+' '_-'
```

Keep the key pair stable: a new pair invalidates all existing subscriptions. Users enable push per device under *Persönlicher Bereich → Benachrichtigungen*.

## Documentation

| Document                                                                          | Description                     |
|-----------------------------------------------------------------------------------|---------------------------------|
| [Architecture (arc42)](docs/arc42/arc42.md)                                       | Full architecture documentation |
| [Personal Dashboard Concept](docs/concepts/personal-dashboard/README.md)          | Personal dashboard concept      |
| [ADRs](docs/adr/)                                                                 | Architecture Decision Records   |
| [Features – First Version](docs/features-first-version.md)                        | Technical TODO list for MVP     |
| [Release Notes](docs/releasenotes/RELEASENOTES.md)                                | Version history                 |
| [Coding Guidelines – Architect](docs/coding-guidelines/role-architect.md)         | Architectural conventions       |
| [Coding Guidelines – Backend](docs/coding-guidelines/role-backend-developer.md)   | Backend coding conventions      |
| [Coding Guidelines – Frontend](docs/coding-guidelines/role-frontend-developer.md) | Frontend coding conventions     |
| [Coding Guidelines – Reviewer](docs/coding-guidelines/role-reviewer.md)           | Code review conventions         |
| [Coding Guidelines – Test Engineer](docs/coding-guidelines/role-test-engineer.md) | Testing conventions             |

## Building & Testing

```bash
# Full build (includes tests and static analysis)
./gradlew build

# Tests only
./gradlew test
```

## License

[MIT](LICENSE)

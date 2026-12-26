# Family Wall

# Introduction and Goals

## Requirements Overview

The application provides login, user administration, project and goal management, and personal stage planning. See the [personal dashboard concept](https://github.com/christiangroth/family-wall/blob/main/docs/concepts/personal-dashboard/README.md) for the broader direction.

### Roles

| Role       | Description                                                               |
|------------|---------------------------------------------------------------------------|
| Admin      | App administrator. Manages users.                                         |
| User       | Registered user. Manages personal projects, goals, and stage planning. |
| Monitoring | Access to the Tools menu (reduced `/health` page, external Grafana/Atlas links, docs). |

### User Management

- Self-registration is not supported; only an Admin can register new accounts.
- An Admin can: register users, delete accounts, block/unblock accounts, reset passwords.
- Every account has a unique username, a bcrypt password hash, and one or more roles.

### Personal Planning

- Users organize projects and goals, configure a planning rhythm, and plan projects and goals for the current and next stage.
- Past stages remain available as planning history.
- See the [personal dashboard concept](../concepts/personal-dashboard/README.md) for the broader direction.

## Quality Goals

...

## Stakeholders

...

# Architecture Constraints

| Constraint                      | Rationale                                                                                   |
|---------------------------------|---------------------------------------------------------------------------------------------|
| Team size and governance        | Keep process/tooling suitable for single person pet-project .                               |
| No self-registration            | The platform is invite-only; all accounts are created by an admin.                          |
| No separate frontend deployment | Qute SSR keeps the stack simple; no npm/Node.js build step.                                 |
| Deployment platform             | Use Docker Swarm deployment on existing Server.                                                |
| Database platform               | Use free MongoDB Atlas cluster, suitable for the domain's data model and scalability needs. |

# Context and Scope

## Business Context

Family Wall is a personal dashboard shell. Users manage their own focus planning and personal calendar sources.

**External actors:**

| Actor | Interaction                                                                               |
|-------|-------------------------------------------------------------------------------------------|
| Admin | Registers, blocks, resets passwords for, and deletes user accounts                        |
| User  | Manages personal focus planning and iCal calendar sources  |

## Technical Context

| Component      | Technology                     | Notes                                                        |
|----------------|--------------------------------|--------------------------------------------------------------|
| Backend        | Quarkus (Kotlin, JVM / native) | Hexagonal architecture; all business logic in `domain-impl`  |
| Templating     | Qute (Quarkus SSR)             | Server-side rendering; no separate frontend project          |
| Database       | MongoDB                        | Document model for dynamic entity schemas                    |
| Authentication | Cookie-based (AES session)     | Bcrypt password hashing; role-enforced via `QuarkusIdentity` |
| Reverse proxy  | Traefik                        | TLS termination and HTTPS                                    |
| CI/CD          | GH Actions                     | Build, test, package, and deploy pipeline                    |

# Solution Strategy

| Goal              | Design decision                                                                                                  |
|-------------------|------------------------------------------------------------------------------------------------------------------|
| Correctness       | ...                                                                                                              |
| Security          | Role-based access via `QuarkusSecurityIdentity`; Report sandbox (concept TBD); `HttpOnly` AES session cookie.    |
| Reliability       | External operations (notifications, …) are delivered on a best-effort basis.                                     |
| Maintainability   | Hexagonal architecture with strict module-dependency rules; zero infrastructure in `domain-api` / `domain-impl`. |
| Flexible schemas  | MongoDB document model maps naturally to dynamic Entity/Property definitions.                                    |
| Simple deployment | Quarkus native Docker image + Docker Swarm; MongoDB Atlas as database backend.                                   |

# Building Block View

## Whitebox Overall System

...

### Module Overview

Base package: `de.chrgroth.familywall`

| Module                  | Direction | Responsibility                                                                        |
|-------------------------|-----------|---------------------------------------------------------------------------------------|
| `domain-api`            | –         | Ports (interfaces) and domain model only – zero infrastructure                        |
| `domain-impl`           | –         | Business logic implementing the inbound port interfaces                               |
| `adapter-in-starter`    | inbound   | One-time startup beans (starters) for data migrations and one-time bugfixes           |
| `adapter-in-web`        | inbound   | HTTP endpoints, Qute SSR templates, cookie auth mechanism                             |
| `adapter-out-ical`      | outbound  | Fetches and parses iCal feeds (RFC 5545), incl. HTTP Basic Auth, redirects and TZID   |
| `adapter-out-mongodb`   | outbound  | MongoDB persistence: users, personal calendars, planning data, readiness health check |
| `adapter-out-scheduler` | outbound  | Reads Quarkus scheduler metadata for health/cronjob display, reports failed jobs      |
| `adapter-out-slack`     | outbound  | System notifications (`NotificationPort`) to a Slack incoming webhook                 |
| `adapter-out-webpush`   | outbound  | Web Push delivery: RFC 8291 payload encryption and VAPID (RFC 8292), JDK crypto only   |
| `application-quarkus`   | –         | Wiring only: CDI, configuration, integration tests                                    |

### External Dependencies

Provided via [`<STARTERS_REPOSITORY_URL>`](<STARTERS_REPOSITORY_URL>) (GitHub Packages). Three artifacts:

- `domain-api` – contracts: `Starter`, `StarterSkipPredicate`, `StarterCompletionFlag`
- `domain-impl` – execution orchestration and startup observer
- `adapter-out-persistence-mongodb` – MongoDB persistence for starter execution state

## Level 2

**Project module** (`ProjectManagementPort` / `ProjectManagementService`):

- Outbound port: `ProjectRepositoryPort` (MongoDB collection `project`, one document per project with `parentId`). Every project is its own aggregate; tree operations
  (subtree deletion, cycle check on move) load all projects of the owner and work on the in-memory tree (`descendantIdsOf`).
- Goals are part of the project aggregate and stored embedded in the project document.

**Planning module** (`PlanningManagementPort` / `PlanningManagementService`):

- Outbound port: `PlanningRhythmRepositoryPort` (MongoDB collection `planning_rhythm`, one document per user with the user id as `_id`).
- A `PlanningRhythm` has a unit (days/weeks), a length and a fixed anchor date; stages repeat seamlessly from the anchor in both directions. `stageContaining(date)` and
  `stageAfter(stage)` are pure, date-based domain logic (no time zones or DST involved). For week rhythms the anchor is the most recent start day on or before the day the
  rhythm is saved, so today always lies in the current stage; it is kept as long as start day and length stay unchanged (e.g. when only the rules change).
- Rules (max. projects per stage, max. goals per project) are stored with the rhythm and enforced by the stage planning.
- `StagePlanningService` (`StagePlanningPort`) manages **stage plans** (MongoDB collection `stage_plan`, one document per user and stage start): selected projects
  of any level plus optional single-line stage goals per project. Only the current and the next stage can be changed. Plans store their own period, so a rhythm
  change never moves an already planned stage: the current stage is the planned one containing today (otherwise derived from the rhythm), the next stage follows it.
- Deleting a project that is part of a stage starting on or before today archives its subtree instead (stage history stays consistent); future stage plans just lose
  the deleted projects.

# Runtime View

...

# Deployment View

## Infrastructure Level 1

The application is deployed on Docker Swarm. Traefik handles routing, TLS termination, and HTTPS. The database is hosted on MongoDB Atlas.

The application container runs with `TZ=Europe/Berlin` (`deploy/docker-stack.yml`): "today" and all displayed times use the system default zone. iCal
date-times are interpreted per RFC 5545 (`Z` = UTC, `TZID` = local time in that zone, floating = system default zone; all-day values as UTC midnight dates).

| Component     | Technology              | Notes                                       |
|---------------|-------------------------|---------------------------------------------|
| Application   | Quarkus (native Docker) | Deployed as a Docker Swarm service          |
| Reverse Proxy | Traefik                 | TLS configuration managed by platform setup |
| Database      | MongoDB                 | Only a single environments for prod         |

Quarkus non-application endpoints (`/q/health`, `/q/metrics`, ...) are served on the management interface (port 9000), not on the application port
8080. Traefik only routes port 8080, so these endpoints are not reachable from the internet. Inside the stack network, the Docker `HEALTHCHECK`
probes `localhost:9000/q/health/live` and Grafana Alloy scrapes `quarkus:9000/q/metrics`. Port 9000 is neither exposed nor published.

## Infrastructure Level 2

Secrets are never stored in deployment configuration – always provided via environment variables from a `.env` file that is not checked into Git.

### Web Push

Push notifications need no deployment configuration. The VAPID key pair is generated on first use (P-256, JDK crypto) and stored as a single
document in the `push_settings` collection: the public key in plain text, the private key encrypted with the token encryption (AES-GCM). Storing is
insert-if-absent, so concurrent first uses keep one key pair. The VAPID subject defaults to a generic https origin. If the stored private key cannot be
decrypted (e.g. after changing `APP_TOKEN_ENCRYPTION_KEY`), push is unavailable and the notification settings page shows a hint; deleting the
document generates a new pair, after which users enable push again per device.

### Slack System Notifications

System events are posted to a Slack incoming webhook configured via `SLACK_WEBHOOK_URL`: application started (with version) and about to stop, the
generated credentials of bootstrap users (admin, monitoring), starters whose last execution failed (checked after all starters ran on startup) and scheduled
job runs that ended with an exception, and one summary per load history run (nightly or background bootstrap) in which users failed (user id and reason only).
The variable is optional: without it the application starts normally and every notification is a no-op (logged at
debug level). Sending is best effort, failures are only logged. Single events can be switched off via `app.slack.system-notifications.*`.

### Deployment Workflow

Build the application as a Quarkus native Docker image, push to GitHub Container Registry and deploy via Docker Swarm.

### Release Process

- **Release plugin** – `net.researchgate.release` manages version bumping and Git tagging
- **Release-Notes plugin** – custom Gradle plugin (`<RELEASE_NOTES_PLUGIN_ID>`) maintained in `<RELEASE_NOTES_PLUGIN_REPOSITORY_URL>`
- **CI/CD** – the workflow runs `./gradlew build` on every push; runs `./gradlew release` only on pushes to `main`; after release, deployment descriptors are
  transferred and deployed using the project's deployment automation. All secrets must be configured in the CI secret store.
- **Snippet requirement** – every branch that is not `main` or `dependabot/*` **must** contain at least one release note snippet in `docs/releasenotes/snippets/`; the build fails
  without it. Create snippets with the corresponding Gradle tasks (`releasenotesCreateFeature`, `releasenotesCreateBugfix`, …); filenames follow the pattern
  `{branch-last-segment}-{type}.md`

# Cross-cutting Concepts

## Testing Strategy

Tests follow the *Test Your Boundaries* principle mapped to the hexagonal architecture:

| Layer                   | Entry point                            | Test doubles                                            | Module                    | Framework                     |
|-------------------------|----------------------------------------|---------------------------------------------------------|---------------------------|-------------------------------|
| 1 – Domain logic        | Inbound port (`*Port` in `domain-api`) | MockK mocks for all outbound ports                      | `domain-impl`             | JUnit 5 + MockK               |
| 2 – Outbound adapters   | Outbound port interface                | None – real infra (MongoDB dev-service, external mocks) | `application-quarkus`     | `@QuarkusTest`                |
| 3 – Inbound adapters    | HTTP endpoint / scheduler `run()`      | CDI mocks via `@InjectMock`                             | `application-quarkus`     | `@QuarkusTest` + REST Assured |
| 4 – App wiring          | Health/metrics (management port)       | None                                                    | `application-quarkus`     | `@QuarkusTest`                |
| 5 – Adapter-local logic | Class under test                       | MockK mocks                                             | individual adapter module | JUnit 5 + MockK               |

Layer 5 applies to adapter modules where the logic is pure (e.g. `adapter-in-starter`, `adapter-out-scheduler`).

## Authentication and Access Control

Authentication is cookie-based:

- The user logs in via a username/password form (`POST /login`).
- On success, a `LoginServicePort` validates the credentials; the password hash is verified against the stored bcrypt hash.
- An encrypted session token (AES via `TokenEncryptionPort`) is written into an `HttpOnly` cookie named `<SESSION_COOKIE_NAME>`.
- Every subsequent request is authenticated by `CookieAuthMechanism`, which decrypts the cookie, loads the user from `UserRepositoryPort`, and builds a `QuarkusSecurityIdentity`
  with the user's roles.
- On logout (`GET /logout`), the cookie is invalidated by setting it to an empty value with `maxAge=0`.
- Users can have one or more of the roles (`USER`, `ADMIN`, `MONITORING`), which control which dashboard is shown after login and which navigation items are visible.

## Error Handling

All domain failures are represented as typed `DomainError` values wrapped in Arrow's `Either<DomainError, T>`.

- Port interfaces return `Either<DomainError, T>` instead of raw domain objects or throwing exceptions.
- Infrastructure adapters (`adapter-out-*`) catch all exceptions at the adapter boundary and convert them to typed `Either.Left<DomainError>` values – no exceptions cross port
  boundaries.
- Domain services compose multiple fallible operations using the Arrow `either { }` DSL with `bind()`.
- Web adapters translate `Either.Left<DomainError>` to HTTP error responses (redirect with `?error=<code>`).
- Error codes follow the convention `<AREA>-<NNN>` (e.g. `LOGIN-001`). Codes are stable once published.

## Health Page

The `/health` page (roles `ADMIN`, `MONITORING`) is reduced to essential runtime status: overall status, build version, database connectivity, starter completion status,
and an overview of scheduled jobs. Logs, metrics, and database inspection are handled externally via Grafana Cloud and MongoDB Atlas.

## Scheduler Jobs

Scheduler metadata is exposed on `/health`; no calendar polling job is used.

## Starters

One-time startup beans for data migrations, schema changes, and one-time bugfixes. Each starter executes exactly once in `NORMAL` (prod) mode; failed starters are retried on the
next application start. The Quarkus scheduler is blocked until all starters succeed. `DropLegacyCollectionsStarter` drops the removed legacy collections
(`family`, `family_calendar`, `calendar_event`, `freestyle_plan`, `personal_calendar`, `working_hours`) if they exist.

## Frontend Approach

No separate frontend project. The UI is rendered server-side using Quarkus Qute templates. Dynamic interactions are handled via vanilla JS with the fetch API. No React, Vue, npm,
Node.js, or build steps are required.

**Technology stack:**

- Templates: Qute (Quarkus SSR)
- CSS: Bootstrap 5 via WebJar
- Interactivity: Vanilla JS (fetch API)
- Icons: Font Awesome via WebJar
- Live Updates: Server-Sent Events via native `EventSource` API
- Markdown rendering: marked via WebJar (docs and release notes pages)

**Design target:** The primary use case is a smartphone. All pages must work on narrow screens. Tables must be wrapped in `<div class="table-responsive">`.

**Design:** All pages share one calm design with a light and a dark mode. `dashboard/base.css` holds the font, the color tokens (`data-theme` on `<html>`) and
the reset; `dashboard/theme.js` picks the mode (stored as `wall-theme` in localStorage, otherwise the OS setting) before the page renders, and every theme toggle switches it
immediately. The dashboard (`dashboard.css`) and the planning page (`planning.css`) are standalone pages; all other pages use the layout `templates/shell.html` with
`dashboard/shell.css`, which keeps Bootstrap for grid, utilities, modals, dropdowns and collapses and maps its components onto the same tokens. Reusable Qute tags live in
`templates/tags/`. See `docs/coding-guidelines/role-frontend-developer.md` for the class reference.

**Navigation concept:** Every page has one back link at the top left (`{#back}` insert of `shell.html`, class `.shell-back`, `data-testid="back-link"`) that leads to where
the page belongs: every page (planning, connections, devices, notifications, profile, administration, technical pages) leads back to the dashboard, the user list leads
back to the administration overview. There is no separate settings overview: every page carries the same gear menu at the top right (tag `gear-menu`, script
`/dashboard/gear-menu.js`). Its first row holds theme, language (monitoring only), profile and logout as icons, below follow planning, devices, connections and, for
admins, the administration, and after a separator the technical links for admins and monitoring. The dashboard header adds a bell (notifications), the other pages a back
arrow; the read-only wall shows no menu. The former `/ui/me` redirects to the dashboard.

## Documentation and Release Notes Serving

Architecture documentation (`docs/arc42`), ADRs (`docs/adr`), and release notes (`docs/releasenotes`) are served to the logged-in user directly from the application. A Gradle copy
task bundles the Markdown files into the `adapter-in-web` classpath at build time. A `DocsResource` endpoint reads and passes the raw Markdown to Qute templates; the `marked`
WebJar renders it in the browser.

## Configuration

All sensitive configuration is provided via environment variables:

...

# Architecture Decisions

| ADR                                                         | Title                                              |
|-------------------------------------------------------------|----------------------------------------------------|
| [0001](../adr/0001-using-arc42-as-project-documentation.md) | Using arc42 as Project Documentation               |
| [0002](../adr/0002-backend-hexagonal-architecture.md)       | Backend: Hexagonal Architecture                    |
| [0003](../adr/0003-no-separate-frontend-project.md)         | No Separate Frontend Project                       |
| [0004](../adr/0004-using-ai-coding-agents.md)               | Using AI Coding Agents                             |
| [0005](../adr/0005-error-handling-concept.md)               | Error Handling: Arrow Either&lt;DomainError, T&gt; |
| [0006](../adr/0006-i18n-message-bundle-architecture.md)     | i18n Message-Bundle Architecture with Pseudo-Locale QA Technique |
| [0007](../adr/0007-precomputed-read-models-per-ui-page.md)  | Precomputed Read Models per UI Page (Scoped CQRS Exception) |

# Quality Requirements

## Quality Requirements Overview

...

## Quality Scenarios

...

# Risks and Technical Debts

## Risks

...

## Technical Debts

...

# Glossary

...

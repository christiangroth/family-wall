# Family Wall

# Introduction and Goals

## Requirements Overview

The application is a private family organiser. It lets families share a calendar view based on iCal feeds.

> **Planned change:** Family Wall is being rebuilt into a personal day dashboard. It will act as a login shell and connection configuration on top of Nextcloud (appointments, TODOs, birthdays) and Grafana Cloud (system status). Family management, family calendars and iCal polling will be removed. See [docs/concepts/personal-dashboard](https://github.com/christiangroth/family-wall/blob/main/docs/concepts/personal-dashboard/README.md) and the issue series "Persönliches Dashboard (1/15)…(15/15)". This document will be updated as the rebuild progresses.

### Roles

| Role       | Description                                                               |
|------------|---------------------------------------------------------------------------|
| Admin      | App administrator. Manages users.                                         |
| User       | Registered family member. Can create/join families and manage calendars.  |
| Monitoring | Access to the Tools menu (health, config, logs, metrics, MongoDB viewer). |

### User Management

- Self-registration is not supported; only an Admin can register new accounts.
- An Admin can: register users, delete accounts, block/unblock accounts, reset passwords.
- Every account has a unique username, a bcrypt password hash, and one or more roles.

### Family Management

- Any registered user can create a family. A family has a human-readable name and a UUID as its database identifier.
- The creator of a family becomes its **Owner**. Only the Owner may invite other users, assign member emojis, and remove members.
- Each family member can optionally be assigned an emoji by the Owner; this emoji is used for display purposes across the application.
- When a user is invited to a family, the invitation appears on their personal dashboard. They can **accept** or **decline**; declining deletes the invitation.
- After login, every user lands on the top-level dashboard (`/ui/dashboard`), regardless of the number of families (no automatic redirect into a family). It is a tile page
  with one tile for the personal area (`/ui/me`), one tile per family (`/ui/{familyId}/dashboard`) and a tile to create a new family; pending invitations are listed above
  the tiles and can be accepted or declined there.
- The family Owner sees an additional link to the user-management page (`/ui/{familyId}/users`). Access to this page is restricted to the Owner.

### Appointments (Calendar)

- Family calendars are **references to personal calendars** of active family members (see Personal Settings). A member links one of their own personal calendars to the
  family; name, URL and credentials stay with the personal calendar, the family may override the colour.
- Per reference, **visibility filters** (regex on the title, include or exclude) decide which events flow into the family at all: without include filters everything is
  included, exclude filters always win.
- Only the owner of the personal calendar can unlink it from a family; visibility filters and filter rules can be edited by every active member. When the owner leaves the
  family or deletes the personal calendar, the reference is removed.
- Calendars are **read-only**. Every referenced personal calendar is polled every 15 minutes, fetched once and distributed to all referencing families; events older than 14 days
  are automatically deleted from the database.
- Per calendar, **filter rules** can be defined. A filter rule is a regex applied to the event title. When a rule matches, the associated family member is assigned to that event. Multiple rules can match the same event, resulting in multiple member assignments.
- The family dashboard renders a calendar view:
  - **Default (a):** All events are shown when the user has no assigned events.
  - **Filtered (b):** Only the user's own assigned events are shown. This mode can be toggled when assignments exist.
- The calendar always displays **today + next 2 days** by default. The user can switch to **today only** or **today + next 6 days**.

### Personal Settings

- Every user can link their own iCal calendars (e.g. Nextcloud `?export` URLs) once as a **personal setting**, independent of any family: name, URL, colour and optional
  Basic Auth credentials. A connection test is available, using the stored password when an existing calendar is tested with a blank password field.
- In the same way, users can link their **task lists** (iCal VTODO, e.g. Nextcloud Tasks). Only open tasks count: tasks with status COMPLETED/CANCELLED or a completion
  timestamp are ignored; recurring tasks are expanded like recurring events, tasks without any date are kept as undated tasks.
- Personal calendars and their credentials are only visible to their owner; the stored password is never sent back to the browser.
- Calendar passwords are stored encrypted (AES-GCM), never in plain text; they are only decrypted right before a calendar is fetched.
- The **personal area** (`/ui/me`) bundles everything that belongs to a user independent of families. It contains the user's **projects**: a private hierarchy of
  arbitrary depth (e.g. `IT > Coding > Family-Wall`). Projects can be created, renamed, moved (never into their own subtree), archived/restored (always together with their
  subtree) and deleted together with their subtree; names are single-line, at most 100 characters and unique among siblings.
- Every project (on any level) has **goals**: single-line text of at most 250 characters, an optional due date and a status (open/done). The project tree shows
  the number of open goals and the next due date; overdue open goals are highlighted.
- A **planning rhythm** per user defines recurring planning periods (*stages*), e.g. two weeks starting Monday or 10 days from a start date, plus optional
  rules for the stage planning (max. projects per stage, max. goals per project). The rhythm is configured on a sub page of the stage planning
  (`/ui/me/stages/rhythm`); the current stage is shown on the stage planning tile of the personal area.
- In the **stage planning** the user picks projects (any level) and optional stage goals for the current and the next stage, within the rules of the rhythm.
  Open project goals are offered as suggestions; past stages remain visible as history.
- Typical **working hours** per weekday (none, one or several non-overlapping time ranges) are a personal setting; they are shown in the stage calendar.
- The **stage calendar** on the stage planning page is a read-only view of the current or next stage: all events and due tasks of the personal calendars and
  task lists (recurrences expanded over the whole stage), undated tasks separately, and the working hours. "Reload" fetches all sources again.
  Stages of whole weeks (week rhythms, 7 day rhythms) are laid out as a week grid starting with the stage's first weekday, all others as auto-wrapping day tiles.
- See [docs/concepts/personal-focus-planning.md](../concepts/personal-focus-planning.md) for the overall concept these settings are part of.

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

Family Wall is a private, invite-only family organiser. Families manage their shared calendar by connecting iCal feeds and optionally assigning events to individual family members.

**External actors:**

| Actor | Interaction                                                                               |
|-------|-------------------------------------------------------------------------------------------|
| Admin | Registers, blocks, resets passwords for, and deletes user accounts                        |
| User  | Creates or joins families; manages iCal calendars; views and filters the shared calendar  |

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
| `adapter-in-scheduler`  | inbound   | Quarkus scheduler implementation / cronjobs                                           |
| `adapter-in-web`        | inbound   | HTTP endpoints, Qute SSR templates, SSE adapters, cookie auth mechanism               |
| `adapter-out-config`    | outbound  | Reads Quarkus/MicroProfile config and environment variables for health/config display |
| `adapter-out-ical`      | outbound  | Fetches and parses iCal feeds (RFC 5545), incl. HTTP Basic Auth, redirects and TZID   |
| `adapter-out-mongodb`   | outbound  | MongoDB persistence: user repository, family calendars/events, MongoDB viewer, stats   |
| `adapter-out-scheduler` | outbound  | Reads Quarkus scheduler metadata for health/cronjob display                           |
| `adapter-out-slack`     | outbound  | Slack notification adapter                                                            |
| `application-quarkus`   | –         | Wiring only: CDI, configuration, integration tests                                    |

### External Dependencies

Provided via [`<STARTERS_REPOSITORY_URL>`](<STARTERS_REPOSITORY_URL>) (GitHub Packages). Three artifacts:

- `domain-api` – contracts: `Starter`, `StarterSkipPredicate`, `StarterCompletionFlag`
- `domain-impl` – execution orchestration and startup observer
- `adapter-out-persistence-mongodb` – MongoDB persistence for starter execution state

## Level 2

**Calendar module** (`CalendarManagementPort` / `CalendarManagementService`):

- Outbound ports: `FamilyCalendarRepositoryPort`, `PersonalCalendarRepositoryPort` and `CalendarEventRepositoryPort` (MongoDB, `adapter-out-mongodb`), `ICalFetchPort`
  (`adapter-out-ical`), `CalendarRefreshPort` (SSE push, `adapter-in-web`).
- `FamilyCalendar` is a reference from a family to a `PersonalCalendar` (colour override, visibility filters, filter rules); `CalendarEvent` is read-only and only ever written
  by polling – there is no create/edit/delete for individual events. Events are stored per family reference.
- Linking or editing a reference triggers an immediate best-effort poll of the personal calendar so events are up to date without waiting for the next scheduled run; poll
  failures are logged but never block the mutation itself.
- Changes in other aggregates are delivered as synchronous CDI domain events (`model/event`): a changed personal calendar is re-polled, a deleted personal calendar, a removed
  family member (their own calendars only) and a deleted family remove the affected references and their events.
- The starter `FamilyCalendarReferenceMigrationStarter` migrated family calendars of the pre-reference shape once (#96): each became a personal calendar of the family owner
  (reusing one with identical URL and credentials) plus a reference with the same id, so already polled events stayed valid.
- `webcal://` feed URLs (used by Google Calendar and Apple/iCloud secret links) are normalized to `https://` before fetching; the HTTP client follows redirects, since both
  providers may redirect the ICS request.
- Any change to a family's events (poll, calendar add/edit/delete) calls `CalendarRefreshPort.notifyEventsChanged`, which pushes a live update to that family's dashboard via SSE.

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
- `WorkingHoursService` (`WorkingHoursPort`) stores the working hours per user (MongoDB collection `working_hours`, user id as `_id`); ranges must end after
  they start and must not overlap on the same day (at most 5 per day).
- `StageCalendarService` (`StageCalendarPort`) builds the stage calendar **on demand**, not from the polled family events: stages can lie further in the future
  than the polling window and event retention cover. It fetches every personal source live via `ICalFetchPort` with a `FetchWindow` around the stage (the parser
  expands recurrences within that window), places entries on the days of the stage in the server's time zone (multi-day entries on every covered day) and reports
  unreachable sources instead of failing. There is no cache; reloading simply requests the calendar again.

**Personal calendar module** (`PersonalCalendarManagementPort` / `PersonalCalendarManagementService`):

- Outbound ports: `PersonalCalendarRepositoryPort` (MongoDB collection `personal_calendar`) and `ICalFetchPort` (`fetch` for VEVENTs, `fetchTasks` for VTODOs; connection
  test only, no polling yet).
- `PersonalCalendar.kind` distinguishes calendars (`EVENTS`) from task lists (`TASKS`); the kind is fixed when the source is added.
- `PersonalCalendar` belongs to exactly one user (`ownerId`); calendars of other users are reported as not found, so their existence is not disclosed.
- A blank password with an unchanged auth username keeps the stored password on update and connection test.
- Passwords are encrypted in the domain via `TokenEncryptionPort` (AES-GCM, key `APP_TOKEN_ENCRYPTION_KEY`, same as for session cookies) before a personal calendar is
  saved: `PersonalCalendar.authCredentials` holds a `StoredPassword.Encrypted`; `CalendarCredentialEncryption` decrypts it into `CalendarAuthCredentials` right before
  `ICalFetchPort` is called (polling, stage calendar, connection test). The MongoDB document only contains `authCredentials.encryptedPassword`.
- Documents written before encryption still carry a plain `authCredentials.password`; they are read as `StoredPassword.LegacyPlaintext` and keep working until the starter
  `CalendarPasswordEncryptionStarter` (`PersonalCalendarCredentialMigrationPort`) has encrypted them once. Saving such a calendar encrypts its password as well.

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

## Server-Sent Events (SSE) and Live Updates

SSE adapters (e.g. `HealthSseAdapter`, `CalendarSseAdapter`) hold per-key (per-user or per-family) lists of `MultiEmitter`s and implement an outbound notification port. When the
domain calls the port, the adapter emits a named string event to every connected emitter for that key. The matching resource exposes a `GET` endpoint producing
`MediaType.SERVER_SENT_EVENTS` that returns the adapter's `Multi<String>` stream for the caller's key. The frontend connects via `connectSse(url, onMessage)` and reacts to named
events by re-fetching and swapping the affected fragment (`fadeUpdate`).

## Scheduler Jobs

| Job                                | Schedule           | Module                 | Responsibility                                                                |
|-------------------------------------|--------------------|------------------------|--------------------------------------------------------------------------------|
| `CalendarPollScheduler.pollAllCalendars` | every 15 minutes (`0 */15 * * * ?`) | `adapter-in-scheduler` | Polls every family calendar's iCal feed, re-derives events and member assignments via filter rules, and prunes events older than 14 days. Failures for one calendar do not stop polling of the others. |

## Starters

One-time startup beans for data migrations, schema changes, and one-time bugfixes. Each starter executes exactly once in `NORMAL` (prod) mode; failed starters are retried on the
next application start. The Quarkus scheduler is blocked until all starters succeed.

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

**Reusable UI components** are defined as CSS classes in `layout.html` and Qute tags in `templates/tags/`. Templates must use these component classes (e.g. `.app-card`,
`.app-table`, `.app-modal-content`, `.app-accordion-item`, `.breadcrumb-link`) instead of inline styles. See `docs/coding-guidelines/role-frontend-developer.md` for the full
class reference.

**Navigation concept:** Each page deeper than the dashboard root uses a breadcrumb trail at the top of the content area. The breadcrumb always starts with a home icon
(`{#breadcrumb-home ...}` tag) pointing to the role-specific dashboard, followed by intermediate items as `<a class="breadcrumb-link">` links, and ends with the current
page as a non-clickable `<li class="breadcrumb-item active">` item.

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

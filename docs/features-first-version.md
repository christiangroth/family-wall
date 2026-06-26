# Features – First Version: Technical TODO List

This document tracks the implementation tasks for the first feature version of Family Wall.
It covers **Family Management** and **Appointments (Calendar)** as defined in the requirements.

---

## Family Management

Family and member management (create/delete families, invite/manage members, accept/decline
invitations, remove members, self-service emoji) is implemented, including the post-login
redirect logic (0 families or pending invitations → `/ui/dashboard`; exactly 1 family and no
pending invitations → `/ui/{familyId}/dashboard`; otherwise → `/ui/dashboard` for the user to pick).

---

## Appointments (Calendar)

### Domain Model

- [ ] Create `FamilyCalendar` entity with fields: `id` (UUID), `familyId`, `name`, `icalUrl`, `authCredentials` (optional), `colour`, `filterRules` (list of `CalendarFilterRule`)
- [ ] Create `CalendarFilterRule` value object with fields: `pattern` (regex), `memberId`
- [ ] Create `CalendarEvent` entity with fields: `id`, `calendarId`, `familyId`, `title`, `start`, `end`, `assignedMemberIds` (derived from filter rules at poll time)
- [ ] Define `DomainError` codes for calendar operations (e.g. `CALENDAR-001` through `CALENDAR-NNN`)

### Ports (domain-api)

- [ ] `FamilyCalendarRepositoryPort` – CRUD for calendars per family
- [ ] `CalendarEventRepositoryPort` – store / query / delete events; delete events older than 14 days
- [ ] `ICalFetchPort` – fetch and parse an iCal feed (URL + optional auth)
- [ ] `CalendarServicePort` – use-case operations:
  - add calendar to family
  - update calendar (URL, auth, colour, filter rules)
  - remove calendar
  - poll calendar (fetch → parse → apply filter rules → upsert events → delete old events)
  - get calendar events for family (with optional member filter)

### Business Logic (domain-impl)

- [ ] Implement `CalendarService` with all `CalendarServicePort` operations
- [ ] Apply filter rules: for each event, test each filter rule's regex against the event title; collect matching member IDs
- [ ] Implement event retention: delete events with `end` older than 14 days during each poll
- [ ] Unit-test `CalendarService` with MockK mocks for all outbound ports

### Persistence (adapter-out-mongodb)

- [ ] Create `FamilyCalendarDocument` MongoDB mapping for `FamilyCalendar`
- [ ] Create `CalendarEventDocument` MongoDB mapping for `CalendarEvent`
- [ ] Implement `FamilyCalendarRepository` and `CalendarEventRepository`
- [ ] Index on `calendarId` + `start` for efficient event queries
- [ ] Integration-test repositories against MongoDB dev-service

### iCal Fetch Adapter

- [ ] Implement `ICalFetchAdapter` using an iCal parsing library (e.g. `ical4j` or similar available in the JVM ecosystem)
- [ ] Support HTTP Basic auth for protected feeds
- [ ] Unit-test adapter with a mock HTTP server

### Scheduler (adapter-in-scheduler)

- [ ] Implement scheduler job that polls all active family calendars every 15 minutes
- [ ] Call `CalendarServicePort.poll(calendarId)` per calendar
- [ ] Log polling results; treat individual calendar failures as non-fatal (best-effort)
- [ ] Register scheduler metadata so it appears in the health/tools view
- [ ] Unit-test scheduler with MockK mock for `CalendarServicePort`

### Web / UI (adapter-in-web)

- [ ] **Calendar management** (`GET /ui/{familyId}/calendars`) – any family member
  - List calendars with name, colour, URL, filter rules
  - Add calendar form (name, iCal URL, optional auth, colour)
  - Edit calendar (URL, auth, colour, filter rules)
  - Delete calendar
- [ ] **Calendar view on family dashboard** (`GET /ui/{familyId}/dashboard` – calendar section)
  - Default: show today + next 2 days
  - Toggle: today only / today + 6 days
  - Default display: all events (mode a)
  - Toggle to own events only (mode b) when the user has assigned events
  - Render events with calendar colour and assigned member emojis
- [ ] REST endpoints for calendar CRUD and filter-rule management
- [ ] HTTP adapter tests (REST Assured) for all endpoints

---

## Cross-cutting Tasks

- [ ] Add family and calendar related routes to the navigation / breadcrumb structure
- [ ] Extend SSE events if live calendar updates are desired (post-MVP)
- [ ] Add Starter (one-time migration) tasks if any schema changes are needed on existing data
- [ ] Update arc42 *Scheduler Jobs* and *Building Block View – Level 2* sections once implementation is complete
- [ ] Update arc42 *Configuration* section with any new environment variables (e.g. iCal auth secrets)
- [ ] Create release-note snippets for each merged feature branch

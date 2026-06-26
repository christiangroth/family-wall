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

Calendar integration is implemented: families can link external iCal feeds (with optional HTTP
Basic auth), which are polled automatically every 15 minutes (`adapter-in-scheduler`) and on
add/update. Events are parsed (`adapter-out-ical`), matched against per-calendar filter rules to
derive assigned family members, persisted in MongoDB with a 14-day retention cleanup, and rendered
on the family dashboard for the next 7 days with a today/+2-days/+6-days range toggle and an
all-events/own-events-only filter toggle. Calendar management (add/edit/delete, REST endpoints,
error handling) is available to any active family member at `/ui/{familyId}/calendars`.

Calendars are intentionally **read-only**: there is no functionality anywhere in the system to
create, edit or delete individual calendar events (`CalendarEvent`). The only mutable entity is the
calendar *subscription* itself (`FamilyCalendar`: add/edit/delete a linked iCal feed, including its
auth credentials and filter rules). Events only ever flow one way, from the external iCal feed into
MongoDB via polling. No changes are required to preserve this read-only guarantee for the providers
discussed below.

### Calendar Auth/Connectivity – Open Items

Currently supported by `ICalFetchPort`/`adapter-out-ical`: plain HTTP(S) GET with either HTTP Basic
Auth or no auth at all. Planned primary providers are NextCloud, Google Calendar and Apple
Calendar/iCloud. Assessment per provider:

- [x] **NextCloud** – private calendars are exported via a WebDAV `?export` ICS URL protected with
      HTTP Basic Auth (username + app password, e.g. `https://nextcloud.example/remote.php/dav/.../?export`).
      Already supported, no changes needed.
- [ ] **Google Calendar** – private calendars use a secret `.../private-<token>/basic.ics` URL that
      needs no auth header at all (the secret is the URL itself), but two connectivity gaps remain:
  - [ ] normalize the `webcal://` URL scheme to `https://` before fetching, since Google offers the
        secret link in `webcal://` form
  - [ ] configure the HTTP client to follow redirects (`HttpClient.Redirect.NORMAL`); the current
        `HttpClient.newHttpClient()` default policy is `NEVER`, but Google's ICS endpoint may
        respond with a redirect
- [ ] **Apple Calendar/iCloud** – public/shared calendars also hand out `webcal://` secret links
      (same two fixes as Google above apply). Private iCloud calendars are **not** reachable via a
      simple ICS GET at all – Apple only exposes them via CalDAV (Apple ID + app-specific password,
      using `PROPFIND`/`REPORT` requests instead of fetching a single iCal file). Supporting private
      iCloud calendars would require a separate CalDAV adapter alongside `ICalFetchPort`, which is a
      larger follow-up and out of scope for the current iCal-fetch based design.
- [ ] Revisit whether OAuth2 Bearer-token auth is needed once further providers are added – not
      required for NextCloud/Google/Apple based on the analysis above.

---

## Cross-cutting Tasks

- [ ] Extend SSE events if live calendar updates are desired (post-MVP)
- [ ] Update arc42 *Scheduler Jobs*, *Building Block View – Level 2* and *Configuration* sections
      with the calendar polling job, the new modules/ports, and the iCal auth environment variables

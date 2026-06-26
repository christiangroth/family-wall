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
add/update. `webcal://` feed URLs (Google/Apple secret links) are normalized to `https://` and the
fetch adapter follows HTTP redirects. Events are parsed (`adapter-out-ical`), matched against
per-calendar filter rules to derive assigned family members, persisted in MongoDB with a 14-day
retention cleanup, and rendered on the family dashboard for the next 7 days with a
today/+2-days/+6-days range toggle and an all-events/own-events-only filter toggle. Calendar
management (add/edit/delete, REST endpoints, error handling) is available to any active family
member at `/ui/{familyId}/calendars`, and any change to a family's events (poll, add/edit/delete)
pushes a live dashboard refresh via SSE.

Calendars are intentionally **read-only**: there is no functionality anywhere in the system to
create, edit or delete individual calendar events (`CalendarEvent`). The only mutable entity is the
calendar *subscription* itself (`FamilyCalendar`: add/edit/delete a linked iCal feed, including its
auth credentials and filter rules). Events only ever flow one way, from the external iCal feed into
MongoDB via polling.

### Calendar Auth/Connectivity – Open Items

Supported by `ICalFetchPort`/`adapter-out-ical`: plain HTTP(S) GET with either HTTP Basic Auth or no
auth at all, `webcal://` normalization, and redirect-following – sufficient for NextCloud (WebDAV
`?export` ICS URL with Basic Auth), Google Calendar, and Apple/iCloud public/shared calendars
(secret `webcal://` links, no auth header needed).

- [ ] Private iCloud calendars are **not** reachable via a simple ICS GET at all – Apple only
      exposes them via CalDAV (Apple ID + app-specific password, using `PROPFIND`/`REPORT` requests
      instead of fetching a single iCal file). Supporting private iCloud calendars would require a
      separate CalDAV adapter alongside `ICalFetchPort`, which is a larger follow-up and out of
      scope for the current iCal-fetch based design.

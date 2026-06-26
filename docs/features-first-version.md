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

---

## Cross-cutting Tasks

- [ ] Extend SSE events if live calendar updates are desired (post-MVP)
- [ ] Update arc42 *Scheduler Jobs*, *Building Block View – Level 2* and *Configuration* sections
      with the calendar polling job, the new modules/ports, and the iCal auth environment variables

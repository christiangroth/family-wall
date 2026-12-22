# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Stack

family-wall (Kotlin, Quarkus native, Qute + Vanilla JS, MongoDB) becomes the dashboard app; see [umbauplan.md](umbauplan.md). The mockup in [mockup/](mockup/) is static HTML/CSS/JS with fabricated sample data.

## Users

Chris (primary; only user for now), a developer who manages appointments and TODOs very extensively in Nextcloud (time-planned, many recurring TODOs) and runs several apps/servers monitored in Grafana Cloud. Later: each family member gets their own dashboard. Family members may see Chris's dashboard in passing.

## Product Purpose

A personal day dashboard that pulls together what already lives elsewhere: answer "what is my day, what's next, is everything running?" at a glance. Read-only aggregation; Nextcloud and Grafana stay the source of truth. Success: a glance replaces opening calendar, tasks app and Grafana.

## Positioning

Not a self-built calendar/family platform (the old Family Wall approach). A thin, stateless view over Nextcloud (CalDAV events + VTODO) and Grafana Cloud (Prometheus), designed for glanceability.

## Operating Context

- Viewed on a PC monitor (portrait and/or landscape), quickly on an iPhone SE, optionally on a wall monitor/tablet (bonus, undecided).
- Views may need per-device prioritisation or selection of which blocks are shown.
- Typical day: 15–40 TODOs including recurring ones, many with planned times.

## Capabilities and Constraints

Content blocks (confirmed):
- Appointments today
- Appointment outlook, next 2–3 days
- TODOs today (15–40, timed and recurring; needs grouping/compression)
- Weather
- Birthdays in the next 4 weeks
- System status from Grafana (proposed earlier, metrics not yet chosen)
- Load ("Auslastung") for the next days: count of events + TODOs per day compared to what is normal for that weekday (baseline from history). Later possibly weighted by item size/weight; until then count only.

Light and dark mode are both required. Chosen direction (2026-12-22): "Klassisches Dashboard" (mockup/dashboard.html). "Leitsystem München 72" was rejected as too busy ("zu unruhig"); calm beats expressive for this product.

TODOs live in many separate Nextcloud lists. Some lists are mostly fun/optional and are collapsed by default (count only, expandable) to save space; the others are expanded.

Privacy: items can be marked private (e.g. "buy gift for child"); they render as a lock with no text, not hidden entirely.

Undecided: final device set, which Grafana metrics, interactivity (e.g. ticking TODOs).

## Evidence on Hand

No real data in the mockup; sample data must be plausible but is fabricated and labelled as such.

## Product Principles

1. Glance first: the current moment and the next thing dominate; everything else recedes.
2. Sources of truth stay external; the dashboard never owns data.
3. Density without noise: many TODOs must stay scannable through grouping, not scrolling.
4. Private by default where marked: presence is shown, content is not.
5. One layout system that reflows across phone, portrait and landscape.

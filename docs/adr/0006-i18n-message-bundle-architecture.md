# i18n Message-Bundle Architecture with Pseudo-Locale QA Technique

* Status: accepted
* Deciders: Chris
* Date: 2026-07-26

Technical Story: [Issue #59](https://github.com/christiangroth/family-wall/issues/59)

## Context and Problem Statement

All UI strings were hardcoded directly in Qute templates and in Kotlin resource classes (success/error
messages returned via `ApiResult`). There was no message-bundle infrastructure at all, no systematic way to
detect a newly added hardcoded string that bypassed the convention, and no mechanism analogous to the
pseudo-locale QA technique already used in the sibling projects
[template-app](https://github.com/christiangroth/template-app) and
[other-app](https://github.com/christiangroth/other-app).

How should family-wall organize UI text so that (a) strings live in one place per business area instead of
scattered across templates and Kotlin classes, and (b) missing/forgotten message-bundle usage is visually
detectable during manual QA rather than only found by code review?

## Decision Drivers

* Reuse the pattern already proven in template-app/other-app rather than inventing a new one.
* German (`de`) remains the only real, user-facing locale — this is not a general internationalization
  effort, just a maintainability and QA improvement.
* The QA pseudo-locale must be cheap to keep in sync (no manual translation file to maintain) and must not
  leak to users who have no legitimate reason to use it.
* Minimal new runtime dependencies; Quarkus already ships `@MessageBundle` support as part of `quarkus-qute`.

## Considered Options

1. **Quarkus `@MessageBundle` per business area + build-time-generated `xx` pseudo-locale** (this decision)
2. **Single monolithic message bundle for the whole application**
3. **No message bundles; keep hardcoded strings but add a custom lint/grep check in CI**

## Decision Outcome

Chosen option: **per-business-area `@MessageBundle` interfaces plus a build-time-generated `xx`
pseudo-locale**, mirroring template-app's bundle split and other-app's pseudo-locale character
convention.

* One `@MessageBundle` per business area: `msg` (unqualified default — shared layout/login/error/tags),
  `family`, `calendar`, `plan`, `admin`, `monitoring`, `user` (profile + login errors).
* Each bundle has one German properties file (`messages/<qualifier>_de.properties`); `@Message` methods
  carry no default text — the German string is the sole source of truth.
* A Gradle task (`generatePseudoLocaleMessages` in `adapter-in-web/build.gradle.kts`) regenerates a
  `<qualifier>_xx.properties` file from every `_de.properties` file on every build: every non-whitespace
  character becomes `__`, `{param}` placeholders and whitespace are preserved untouched. The `xx` locale is
  registered via `quarkus.locales=de,xx` with `quarkus.default-locale=de`.
* Unlike the reference implementations, where the pseudo-locale toggle is only disabled in the UI while the
  underlying `lang` cookie is honored unconditionally, family-wall enforces the MONITORING-role restriction
  **server-side**: `AppTemplateGlobals.currentLanguage()` ignores an `xx` cookie value unless the current
  `SecurityIdentity` holds the `MONITORING` role, falling back to `de`. This closes the gap where a
  non-monitoring user could otherwise view `xx` by setting the cookie manually via devtools.

### Positive Consequences

* All UI text for a business area lives in one properties file, easy to review and grep.
* The `xx` pseudo-locale requires zero manual maintenance — it is derived, never hand-written, and can never
  drift out of sync with the German source of truth.
* Missing `@MessageBundle` usage (a template still rendering a literal German/English string) is
  immediately visible during manual QA: it stays readable prose in `xx` mode instead of turning into `__`
  runs.
* The MONITORING-only restriction is enforced where it matters (server-rendered locale), not just hidden in
  the UI.

### Negative Consequences

* Every new UI string now requires touching three places (interface method, properties key, template/Kotlin
  call site) instead of one inline literal — a small but permanent tax on adding new pages.
* `adapter-in-web`'s Kotlin compilation now depends on `compilerOptions.javaParameters = true` for
  parameterized message methods to resolve `{paramName}` placeholders via reflection; this is a project-wide
  compiler flag change scoped to that one module.

## Pros and Cons of the Options

### Per-business-area `@MessageBundle` + build-time `xx` pseudo-locale

* Good, because it matches the already-established, working pattern from template-app/other-app —
  no new pattern to invent or explain.
* Good, because per-area properties files stay small and reviewable instead of one huge file.
* Good, because the pseudo-locale generation is fully automatic and cannot drift.
* Bad, because it introduces boilerplate (one interface method + one properties key) per string.

### Single monolithic message bundle

* Good, because there's only one file to look at.
* Bad, because a single `msg_de.properties` for the whole app would grow to hundreds of unrelated keys,
  making review and merge conflicts harder across concurrent feature branches.

### No message bundles, lint/grep check only

* Good, because zero migration effort and no new runtime dependency.
* Bad, because it only catches the problem after the fact (CI failure) rather than making it visible during
  actual UI testing, and does nothing to reduce scattering of strings across the codebase.

## Links

* [Hexagonal architecture ADR](0002-backend-hexagonal-architecture.md)
* [Error handling concept ADR](0005-error-handling-concept.md)
* [template-app](https://github.com/christiangroth/template-app) — reference implementation for the
  bundle split and `xx` pseudo-locale mechanics.
* [other-app](https://github.com/christiangroth/other-app) — reference implementation for the
  `__`-per-character pseudo-locale convention adopted here.

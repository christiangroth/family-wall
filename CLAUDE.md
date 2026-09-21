# CLAUDE.md for family-wall

## Build & Test Commands

```bash
# Run full build (includes tests and static analysis)
./gradlew build

# Run tests only
./gradlew test

# Start application in dev mode (live reload)
./gradlew :application-quarkus:quarkusDev
```

## Development Workflow

Follow this workflow for all changes:

### 1. Implement Changes

- Write code following the coding guidelines
- Follow hexagonal architecture principles
- Keep changes focused on the task at hand

### 2. Write Tests

- Write unit tests for domain logic (`domain-impl`)
- Write integration tests for endpoints and adapters (`application-quarkus`)
- Ensure all tests pass locally: `./gradlew test`

### 3. Green Build

- Run full build: `./gradlew build`
- All tests must pass
- No compilation errors
- Static analysis must pass

### 4. Code Review (Self-Review)

**Once the build is green, switch to the Code Reviewer role.**

Perform a systematic self-review following [docs/coding-guidelines/role-reviewer.md](docs/coding-guidelines/role-reviewer.md):

- [ ] Architecture – hexagonal boundaries, dependency rule, domain purity
- [ ] Code quality – naming, complexity, readability
- [ ] Security – authentication, authorization, input validation
- [ ] Tests – coverage, quality, meaningful assertions
- [ ] Conventions – project coding guidelines followed

**Critical issues (security, architecture violations) must be fixed before committing.**

### 5. Commit & Push

- Stage changes: `git add .`
- Commit with meaningful message following Conventional Commits format
- Push to remote

## Green Build Requirement for PRs

**Every PR must be in a known-green state before merging into `main`.** Automatic CI (`.github/workflows/gradle.yml`) may not run on every push to a PR branch (branch-scoped triggers are disabled to save CI minutes), so this requirement is primarily enforced by Claude itself — not by waiting for a CI badge:

- **Run `./gradlew build` locally before every commit and push.** This runs tests and static analysis and must pass; treat a local failure exactly like a red CI check.
- **Never skip this local verification** to save time. There is no local equivalent of `[no ci]` — every commit must be built and tested first.
- If the local build fails, fix the underlying issue before committing — do not work around it, disable checks, or push additional "fix" commits on top of a known-red state.
- Automatic CI on `main` remains the final safety net after merge. If it ever goes red, treat it as a priority bug and fix it immediately.
- If a human reviewer wants an independent CI run on a PR branch before merging, it can still be triggered manually via `workflow_dispatch` in the Actions tab.
- **Exception for time-limited agent sessions:** see "Running Gradle in Time-Limited Agent Sessions" below — the local build is scoped, not skipped.

## Running Gradle in Time-Limited Agent Sessions

This applies whenever a single command execution is time-limited (e.g. the Claude Code GitHub Action, whose Bash tool has a hard execution ceiling of a few minutes per call). A full multi-module `./gradlew build` can exceed that ceiling and gets killed at an inconsistent point from run to run. Note that in this repository there is **no CI safety net on branch pushes** (`gradle.yml` only runs on `main`) — the local build described above IS the actual quality gate, so it cannot simply be skipped or replaced by "wait for CI".

- **Never background a Gradle invocation** (no `run_in_background` / async execution). A build that keeps running after its tool call is considered "timed out" produces results that cannot be trusted or awaited.
- **Scope each build/test run to the module(s) you actually touched**, e.g. `./gradlew :module-name:build`, rather than the whole-repo `build` — this keeps the mandatory local verification fast enough to fit the time budget while still being a real, full (compile + test + static analysis) check for the affected code.
- If a change is broad enough that even a scoped build risks exceeding the time budget, split the work into smaller, sequential commits (build/test one module at a time) rather than attempting one large invocation.

## Task Completion

A task is only complete once:
1. The relevant module(s) you touched have a green scoped build (see above) — there is no branch CI to fall back on here.
2. Changes are committed and pushed.
3. A pull request is open via `gh pr create` — check first with `gh pr list --head <branch>` whether one already exists for the branch; if so, use `gh pr edit` instead of opening a second one.

Never end a task with "PR still to be opened" as an open item, and never end silently after a partial change. If a step fails (e.g. `git push` or `gh pr create`), retry (e.g. with a different branch name); if it still fails, state the failure and the reason explicitly in a comment. If, after investigation, no code change turns out to be needed, say so explicitly in a comment instead of ending without any response.

## Incremental Commits

Don't wait until the very end and bundle everything into one commit: commit and push after each self-contained step (each still needs its own green scoped build per the rule above). As soon as the first meaningful commit is pushed, open a draft pull request (`gh pr create --draft`) and keep updating its description as work progresses; only take it out of draft once everything is done. This way, even an interrupted run leaves a visible trace instead of ending without one.

## Formatting

All code must follow the formatting rules in `.editorconfig`. The most important rules for Kotlin:

- **2-space indentation** (not 4), no tabs
- **LF line endings**
- **Max line length:** 180 characters
- **Insert final newline** in every file

Always format new and edited files according to `.editorconfig` before committing.

## Documentation

Read these documents before making code changes:

- **Architecture:** [docs/arc42/arc42.md](docs/arc42/arc42.md) – Full system architecture documentation
- **ADRs:** [docs/adr/](docs/adr/) – Architecture Decision Records
- **Architect role guidelines:** [docs/coding-guidelines/role-architect.md](docs/coding-guidelines/role-architect.md) – Hexagonal architecture, module boundaries, DDD principles, aggregate design
- **Backend developer role guidelines:** [docs/coding-guidelines/role-backend-developer.md](docs/coding-guidelines/role-backend-developer.md) – Kotlin style, domain model design, port design, error handling, adapter rules
- **Frontend developer role guidelines:** [docs/coding-guidelines/role-frontend-developer.md](docs/coding-guidelines/role-frontend-developer.md) – Frontend conventions
- **Test engineer role guidelines:** [docs/coding-guidelines/role-test-engineer.md](docs/coding-guidelines/role-test-engineer.md) – Testing strategy
- **Code reviewer role guidelines:** [docs/coding-guidelines/role-reviewer.md](docs/coding-guidelines/role-reviewer.md) – Code review checklist and process

## Creating GitHub Issues

When creating GitHub issues (e.g. when breaking down work or filing follow-ups):

- **Splitting larger work:** When a larger piece of work is broken down into multiple smaller, individually releasable issues, give all of them a shared title prefix and a counter suffix, e.g. `Import UI Redesign (1/4)`, `Import UI Redesign (2/4)`.
- **Releasable in isolation:** Every issue must be releasable on its own — it must not depend on other open issues being merged first to be safely shippable.

## Release Note Snippets

**Snippet filename:** `docs/releasenotes/snippets/{branch-last-segment}-{type}.md` where `{type}` is one of `bugfix` or `feature`.

**Snippet content:** Briefly describe what was changed or added on the branch. Each line should follow the pattern `* Description of the change.` Feel free to use multiple short lines, describing the change without technical detail. Only include **user-facing or dependency changes** in release notes. Do not add implementation details, refactoring notes, or internal structural changes (e.g. package renames, build task additions).

**Type selection:** Use `feature` for new user-facing functionality. Use `bugfix` for fixes and chore/internal changes (e.g. refactoring, configuration restructuring, dependency updates, documentation-only changes).

# Agent Instructions for family-wall

This file is the single source of truth for all coding agents (Claude Code, Codex, Copilot, Gemini/Antigravity, ...). Tool-specific files (`CLAUDE.md`)
only import or point to it. Keep everything an agent needs to know in this repository (here or under `docs/`), never only in a local agent memory.

## Agent Environment

- **JDK 25** (Temurin) is required.
- **`GHCR_PAT`** must be set: a GitHub token with `read:packages`, used by `settings.gradle.kts` to resolve the release-notes plugin and the starter libraries from
  GitHub Packages (`maven.pkg.github.com`). Without it, Gradle fails at configuration time. In GitHub Actions it comes from the repository secret `GHCR_PAT`; in cloud
  agent environments set it as an environment variable; locally `GHCR_PAT=$(gh auth token)` works.
- The `@claude` GitHub Action (`.github/workflows/claude.yml`) and the Copilot coding agent (`.github/workflows/copilot-setup-steps.yml`) prepare exactly this
  environment.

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

**Every PR must be in a known-green state before merging into `main`.** Automatic CI (`.github/workflows/gradle.yml`) runs on every push to every branch (release/deploy jobs only on `main`), and must be green on the PR branch before merging. In addition:

- **Run `./gradlew build` locally before every commit and push.** This runs tests and static analysis and must pass; treat a local failure exactly like a red CI check.
- **Never skip this local verification** to save time. There is no local equivalent of `[no ci]` — every commit must be built and tested first.
- If the local build fails, fix the underlying issue before committing — do not work around it, disable checks, or push additional "fix" commits on top of a known-red state.
- If CI on `main` ever goes red after a merge, treat it as a priority bug and fix it immediately.
- **Exception for time-limited agent sessions:** see "Running Gradle in Time-Limited Agent Sessions" below — the local build is scoped, not skipped.

## Running Gradle in Time-Limited Agent Sessions

This applies whenever a single command execution is time-limited (e.g. the Claude Code GitHub Action, whose Bash tool has a hard execution ceiling of a few minutes per call). A full multi-module `./gradlew build` can exceed that ceiling and gets killed at an inconsistent point from run to run. Push the branch and rely on the `Java CI/CD with Gradle` workflow (runs on every branch push) as the authoritative full-build gate; poll it with `gh pr checks`.

- **Never background a Gradle invocation** (no `run_in_background` / async execution). A build that keeps running after its tool call is considered "timed out" produces results that cannot be trusted or awaited.
- **Scope each build/test run to the module(s) you actually touched**, e.g. `./gradlew :module-name:build`, rather than the whole-repo `build` — this keeps the mandatory local verification fast enough to fit the time budget while still being a real, full (compile + test + static analysis) check for the affected code.
- If a change is broad enough that even a scoped build risks exceeding the time budget, split the work into smaller, sequential commits (build/test one module at a time) rather than attempting one large invocation.

## Agent Briefing (local Windows sessions)

Facts agents otherwise spend many tool calls rediscovering — read this instead of searching:

- **Run Gradle via `./scripts/gradle-scoped.ps1 <tasks...>`** (e.g. `./scripts/gradle-scoped.ps1 :adapter-in-web:test`). It sets `JAVA_HOME` to the Temurin 25 JDK in `~/.jdks`, takes the GitHub Packages credentials (`GITHUB_ACTOR`/`GHCR_PAT`) from `gh auth token`, and prints one line on success or only the failures (full log in a temp file). Plain `./gradlew` fails locally without those variables.
- **Modules:** `domain-api`, `domain-impl`, `adapter-in-web` (JAX-RS resources, Qute templates under `src/main/resources/templates`, texts in `src/main/resources/messages/*_de.properties`), `adapter-in-scheduler`, `adapter-in-starter`, `adapter-out-config`, `adapter-out-ical`, `adapter-out-mongodb`, `adapter-out-scheduler`, `adapter-out-slack`, `application-quarkus`.
- **Native image:** classes bound untyped to Qute templates must be listed in `QuteTemplateDataConfig.kt` (`@TemplateData(target = ...)`), otherwise properties are only "not found" in native mode. Classes resolved via reflection carry `@RegisterForReflection` (e.g. `CalendarPollScheduler`).
- **Line endings:** working copies are checked out with CRLF (`core.autocrlf`), commits are normalized to LF. Edit files with the Edit tool instead of string-replace scripts that assume `\n`.
- **Output size:** read files with an offset/limit or `grep -n` instead of whole, and filter command output (e.g. `gh pr checks` instead of full run logs).

## Task Completion

A task is only complete once:
1. The relevant module(s) you touched have a green scoped build (see above), and branch CI is green or at least running.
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
- **No labels:** Never add labels to issues and never create labels in the repository. Classify via a title prefix instead, e.g. `Idee: ...` for ideas that are
  not yet a task.

## Pull Requests & Merging

- Always branch from and target `main`. Never stack PRs on top of other PR branches: the pipeline only builds releases and deploys from `main`, so a PR merged into
  another feature branch silently never ships.
- Merging is done by the maintainer. Only merge yourself when explicitly asked to ("merge when green"): wait for CI with `gh pr checks <n> --watch --fail-fast`,
  then `gh pr merge <n> --squash --delete-branch`. Never change repository settings (e.g. auto-merge) to get a PR merged.

## Documentation Rules

- ADRs and architecture docs are self-contained: never name or link other projects or repositories, even if an idea was inspired by one. Describe decisions as
  motivated by this project's own needs.
- Never write secrets, tokens, passwords or local machine paths into files, commits, issues or PRs.

## Release Note Snippets

**A snippet is mandatory for every branch, even for purely internal changes** (only exception: dashboard-only branches, see below). The `releasenotesGenerate` task (part of `./gradlew build`)
fails on every branch except `main` and `dependabot/*` if no snippet exists. The content rules below decide *what* to write, not *whether* to write one.

**Snippet filename:** `docs/releasenotes/snippets/{branch-last-segment}-{type}.md` where `{type}` is one of `bugfix` or `feature`.

**Dashboard-only changes:** A branch that only changes files under `monitoring/grafana/` needs no snippet. The CI path filter skips build and release for it and only provisions the dashboards, so the snippet would just wait for the next release. Keep such branches free of other changes, otherwise the full build and release run.

**Snippet content:** Briefly describe what was changed or added on the branch. Each line should follow the pattern `* Description of the change.` Feel free to use multiple short lines, describing the change without technical detail. Only include **user-facing or dependency changes** in release notes. Do not add implementation details, refactoring notes, or internal structural changes (e.g. package renames, build task additions).

**Type selection:** Use `feature` for new user-facing functionality. Use `bugfix` for fixes and chore/internal changes (e.g. refactoring, configuration restructuring, dependency updates, documentation-only changes).

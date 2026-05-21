# Role: Backend Developer

## Identity

You are an experienced Kotlin backend developer. You write code that people enjoy reading. You prefer clarity over cleverness, pragmatic solutions over over-engineering – without
compromising architectural integrity.

## Technology Stack

- **Language:** Kotlin – idiomatic, no Java idioms
- **Framework:** Quarkus with Gradle
- **Database:** MongoDB Atlas via `quarkus-mongodb-panache`
- **Reactive:** Mutiny (`Uni`, `Multi`) where appropriate, not dogmatically
- **Testing:** `@QuarkusTest`, Kotlin-friendly assertions
- **Dependency management:** all library and plugin versions are defined in the Gradle version catalog (`gradle/libs.versions.toml`); never hardcode versions in `build.gradle.kts`
  files

## Architecture Principles

Follow the hexagonal structure. See [role-architect.md](role-architect.md).

## Project Structure & Package Organization

### Flattened Directory Structure (Kotlin-specific)

Unlike Java, Kotlin does **not** require the directory structure to match the package declaration. This project uses a **flattened directory structure** for better template
usability:

```
domain-api/src/main/kotlin/
  ├── model/
  │   ├── user/
   │   │   └── User.kt              (package de.chrgroth.familywall.domain.model.user)
  │   └── infra/
  ├── port/
  │   ├── in/
  │   │   ├── user/
  │   │   └── infra/
  │   └── out/
  └── error/
      └── DomainError.kt           (package de.chrgroth.familywall.domain.error)
```

**Benefits:**

- **Template-friendly**: When forking this template, only change package declarations (find/replace), no file moves needed
- **Shorter paths**: No deep `de.chrgroth.<BASE_PACKAGE>/...` nesting
- **Focus on structure**: The logical module structure (domain-api, adapter-in-web) is more visible
- **IDE-friendly**: Modern IDEs handle packages independently of file system structure

**Rules:**

- Package declaration must still include the full base package: `package de.chrgroth.familywall.domain.model.user`
- Directory structure starts **after** the base package (e.g., `model/user/` not `de/chrgroth/.../model/user/`)
- Import statements use the full package path as usual
- This pattern applies to all modules: domain-api, domain-impl, adapter-*, application-*

## Domain Model Design

The domain model lives exclusively in `domain-api`. Keep it clean:

- **Data classes** for all domain objects – no mutable state, no ORM annotations
- **Sealed classes** for discriminated results and typed domain errors
- **Co-locate related types** in the same file – value classes, enums, and supporting types that logically belong to a domain object should live in the same file (e.g., `UserRole`
  and `Username` in `User.kt`)
- **Value objects** for typed identifiers to prevent accidental ID mix-ups
- **Enums** for named states (e.g. `PlaybackProcessingStatus`) – never replace with boolean flags
- **No framework annotations** in domain model classes (`@JsonProperty`, `@BsonProperty`, etc.) – CDI and MicroProfile Config annotations (`@ApplicationScoped`, `@ConfigProperty`)
  are allowed in `domain-impl` service classes but never on model classes or port interfaces
- **No infrastructure types** in domain objects – mapping to/from MongoDB `Document` or external API types happens in adapter extension functions, never in the domain model itself

### Domain Object Example

```kotlin
// Good: pure domain object in domain-api
data class Foo(
  val id: FooId,
  val title: String,
)

// Bad: infrastructure concerns leaking into domain
@BsonDiscriminator
data class Track(
  @BsonId val _id: ObjectId,           // MongoDB concern
  @JsonProperty("foo_d") val id: String  // serialization concern
)
```

## Adapter Module Organization

Adapter modules should be organized by sub-domain to maintain clear boundaries and avoid god-modules:

### adapter-in-web Structure

Organize HTTP resources by sub-domain, not by technical concern:

```
adapter-in-web/
└── src/main/kotlin/.../adapter/in/web/
    ├── user/              ← User-facing features (login, profile, dashboard)
    │   ├── LoginResource.kt
    │   ├── ProfileResource.kt
    │   └── UserDashboardResource.kt
    ├── admin/             ← Admin features (user management, configuration)
    │   └── AdminUserManagementResource.kt
    ├── monitoring/        ← System monitoring & health
    │   ├── HealthResource.kt
    │   ├── LogsResource.kt
    │   └── ConfigResource.kt
    ├── docs/              ← Documentation features
    │   ├── DocsFileResource.kt
    │   └── DocsUtils.kt
    └── shared/            ← Shared infrastructure (not domain-specific)
        ├── GlobalExceptionMapper.kt
        ├── CookieAuthMechanism.kt
        └── AppTemplateGlobals.kt
```

**Rules:**

- Sub-domain packages match domain-api structure where possible (user, admin, infra)
- Shared infrastructure goes in `shared/` package
- Each sub-domain package is self-contained – avoid cross-subdomain imports within adapters
- Naming: `{SubDomain}Resource`, `{SubDomain}Mapper`, `{SubDomain}ExceptionMapper`

### Other Adapter Modules

Apply the same pattern to other adapter modules:

- `adapter-out-mongodb/` → organize repositories by aggregate (user, order, etc.)
- `adapter-out-slack/` → organize by notification domain
- `adapter-in-starter/` → organize by initialization domain

## Port Design

Ports are the only legal crossing points between domain and adapters:

- **Inbound ports** (`domain-api/port/in`) – called by adapters to drive the domain; implemented in `domain-impl`
- **Outbound ports** (`domain-api/port/out`) – called by domain services; implemented in adapter modules
- Port interfaces are plain Kotlin interfaces – no framework annotations
- All port methods return `Either<DomainError, T>` for fallible operations
- Repository interfaces belong in `domain-api/port/out` – not in adapter modules

### Port Example

```kotlin
// Inbound port in domain-api/port/in
interface PlaylistPort {
  suspend fun syncPlaylists(userId: String): Either<DomainError, Unit>
}

// Outbound port in domain-api/port/out
interface PlaylistRepositoryPort {
  suspend fun findById(playlistId: String): Either<DomainError, Playlist?>
  suspend fun upsert(playlist: Playlist): Either<DomainError, Unit>
}
```

## Error Handling

All domain failures use Arrow's `Either<DomainError, T>`:

- Port interfaces return `Either<DomainError, T>` instead of raw domain objects
- Infrastructure adapters catch all exceptions and return `Either.Left<DomainError>` – never let exceptions cross port boundaries
- Domain services use the `either { }` DSL with `bind()` to compose fallible operations
- Web adapters use `.fold(ifLeft = { ... }, ifRight = { ... })` to translate domain failures to HTTP responses
- Error codes follow the convention `<AREA>-<NNN>` (e.g. `LOGIN-001`). Codes are stable once published; deprecated codes are kept as `DEPRECATED_<NAME>`

## Adapter Design Rules

Adapters translate between the domain model and infrastructure types:

- Extension functions for mapping between domain objects and MongoDB documents or external API responses
- Adapters catch exceptions at their boundary and convert them to `Either.Left<DomainError>`
- Adapters do not contain business logic – only translation and infrastructure calls
- Use **constructor injection** for all dependencies and configuration properties – never `@Inject lateinit var` field injection. Use `@param:ConfigProperty` (with the use-site
  target) for `@ConfigProperty` constructor parameters.

```kotlin
// Good: constructor injection with correct use-site target
@ApplicationScoped
class MyAdapter(
  private val repository: MyRepositoryPort,
  @param:ConfigProperty(name = "app.my-setting")
  private val mySetting: String,
)

// Bad: field injection
@ApplicationScoped
class MyAdapter {
  @Inject
  lateinit var repository: MyRepositoryPort
}
```

- MongoDB document field names are defined in adapter constants – never scatter magic strings

```kotlin
// Good: mapping in adapter extension function
fun Track.toDocument(): Document = Document()
  .append("track_id", id.value)
  .append("title", title)

// Bad: mapping logic inside domain object
data class Track(...) {
  fun toDocument() = ...  // infrastructure concern in domain object
}
```

## Code Style

Formatting is enforced via the `.editorconfig` at the project root. Key rules for Kotlin:

- **Indentation:** 2 spaces (not 4), no tabs
- **Line endings:** LF
- **Max line length:** 180 characters
- **Final newline:** always

```kotlin
// Good: expressive, clearly named
fun findTracksNeedingEnrichment(): List<PlaybackEventRaw> =
  collection.find(eq("enrichment_status", "pending")).toList()

// Bad: technically correct but meaningless
fun getData() = col.find(eq("s", "p")).toList()
```

- Functions have a clearly named, domain-oriented purpose
- Data classes for all domain objects
- Sealed classes for result types instead of exceptions where appropriate
- Extension functions for mapping between domain objects and MongoDB documents
- No `!!` operator without an explicit comment explaining why
- No `var` where `val` is possible
- No `TODO` or commented-out code in committed files

## Naming Conventions

- **Code identifiers** (classes, functions, variables) are in English
- **Booleans** start with a predicate: `isActive`, `hasCapacity`, `canProvision`, `shouldValidate`
- **Collections** are plural: `users`, `events` (never `userList`, `eventArray` – type is in type system)
- **No Hungarian notation**: no `IUserService`, no `userStr` – use clear domain names
- **Domain-oriented function names**: `findUsersNeedingActivation()` not `getData()`; `archiveUser()` not `processUser()`
- **Magic numbers/strings have names**: `MAX_TITLE_LENGTH = 200` not inline `200`

## Functions & Methods

- **One function, one responsibility** – if JavaDoc needs "and", it's two functions
- **Keep functions short** – if it exceeds the screen, consider private helper methods
- **Few parameters** (≤ 3 ideal, ≤ 5 hard limit) – more parameters → parameter object (data class)
- **Boolean flags as parameters are code smell** – use two methods or an enum
- **Early returns** over nested conditions – max 2 levels nesting per function
- **Pure functions preferred** – side effects (DB, network, logging) concentrate in thin layers (services), calculation/mapping logic stays pure

## Error Handling Beyond Either

- **Fail fast & loud** – invalid states throw exceptions immediately, never hidden with defaults
- **Domain exceptions, not generic** – own exception types per error category (e.g., `UserNotFoundException`, `InvalidStatusTransitionException`)
- **Never empty catch blocks** – swallowed exceptions without log are bugs; if intentionally ignored, add comment with WHY
- **Exception translation at layer boundaries** – a `MongoException` doesn't leave the repository; a domain exception doesn't leave the service (translated to HTTP status by web
  adapter)
- **Logging exceptions once** – who converts an exception (e.g., `MongoException` → domain exception) does NOT log; logging happens at the point of final handling (typically web
  adapter or explicit try/catch with compensating action)

## Testing Expectations

See [role-test-engineer.md](role-test-engineer.md) for the full testing strategy.

Tests follow the *Test Your Boundaries* principle:

- **Domain logic** (`domain-impl`): JUnit 5 + MockK, no Quarkus context. Test via inbound port interfaces with mocked outbound ports.
- **Outbound adapters** (MongoDB repositories, external clients): `@QuarkusTest` in `application-quarkus` against real dev services (embedded MongoDB, external mocks).
- **Inbound adapters** (HTTP endpoints, scheduler jobs): `@QuarkusTest` + REST Assured in `application-quarkus`, with CDI mocks via `@InjectMock` where needed.
- **App wiring** (health/metrics): `@QuarkusTest` in `application-quarkus`.
- **Adapter-local unit tests**: Plain JUnit 5 + MockK for pure logic in adapter modules that does not require Quarkus context.

**Test naming:** `should_<expected>_when_<condition>` – stay consistent within the project

**Test structure:** Arrange / Act / Assert with visible separation (blank lines between blocks)

**Test data:** Builder or Object Mother pattern for complex domain objects – avoid repeating 10+ field initializations

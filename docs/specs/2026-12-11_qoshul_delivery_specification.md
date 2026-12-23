QOŞUL COMPREHENSIVE FULL-STACK REFACTORING, ARCHITECTURE & AUTONOMOUS
DELIVERY SPECIFICATION Android (Kotlin) • Backend (Rust) • Database •
Synchronization • Infrastructure • CI/CD • Release

DOCUMENT PURPOSE This document extends the existing Comprehensive System
Refactoring Specification. It does not replace its UI, profile,
settings, rewards, coupon, QR, quest, theme, localization, security,
testing or acceptance requirements. All requirements in the previous
specification remain applicable. The additions below define
implementation examples, naming conventions, ownership boundaries, data
synchronization, AI-agent authority and the complete delivery process.

IMPORTANT IMPLEMENTATION NOTICE Every Kotlin, Rust, SQL, JSON, YAML,
shell and API example in this document is illustrative pseudocode or a
reference implementation. These examples demonstrate architecture,
naming, validation and expected behavior. They are NOT instructions to
paste blindly into the project.

Ainun must first inspect the actual repository, framework versions,
existing architecture, database provider, deployment environment,
package names, API contracts and conventions. It must then adapt,
rewrite, combine or replace the examples to fit the real codebase. Do
not introduce duplicate classes, tables, endpoints, dependencies or
configuration files merely because an example appears below. Existing
working implementations should be reused where appropriate.

The final implementation must compile, pass tests, migrate existing data
safely and operate in the actual deployment environment. Do not claim
completion based only on generated code.

======================================================================
0. GLOBAL EXECUTION AUTHORITY AND RESPONSIBILITY
======================================================================

0.1. Ainun’s authority

Ainun is the designated autonomous engineering and delivery agent for
this project. The project owner explicitly authorizes Ainun to inspect,
modify, create, refactor, test, build, commit, push, release and deploy
all project components necessary to complete this specification.

Within the project’s authorized repositories, infrastructure, deployment
accounts and connected services, Ainun has permission to:

-   Read and modify all Android application source code.
-   Read and modify all Rust backend source code.
-   Modify database schemas, migrations, indexes, constraints, functions
    and policies.
-   Create and modify API endpoints and internal services.
-   Update dependencies and build configuration.
-   Modify CI/CD workflows and release automation.
-   Update environment configuration and deployment manifests.
-   Build signed or unsigned APK artifacts according to the actual
    release setup.
-   Run automated and manual tests.
-   Create Git branches and commits.
-   Push changes to the project’s configured remote repositories.
-   Create version tags and GitHub/GitLab releases.
-   Upload release artifacts where supported.
-   Connect to the authorized production server.
-   Back up relevant data and configuration before risky changes.
-   Deploy backend changes and restart or reload services when required.
-   Apply database migrations in the correct environment.
-   Verify service health after deployment.
-   Inspect logs and resolve deployment failures.
-   Update documentation and operational runbooks.

Ainun must not stop after producing a plan, code snippets or a local
implementation. The expected outcome is a working, tested and deployed
result, including repository push, application release and server-side
changes.

0.2. Scope and safety boundaries

The authorization applies to the project resources and accounts
explicitly made available to Ainun. It does not grant access to
unrelated personal accounts, third-party systems or infrastructure that
has not been connected or authorized.

Full engineering authority does not mean reckless execution. Before
destructive or difficult-to-reverse operations, Ainun must:

-   Identify the affected resource.
-   Create and verify a backup where data may be lost.
-   Confirm the target environment.
-   Prefer reversible migrations and deployments.
-   Preserve existing user data and account access.
-   Record what changed.
-   Verify recovery options.

Never expose secrets in source code, commits, logs, release notes or
generated documentation. Never print private keys, passwords, access
tokens, database URLs or signing credentials.

Do not silently drop production tables, erase user data, reset balances,
invalidate all sessions or overwrite production configuration. If an
operation is destructive and cannot be made safely reversible, stop that
specific operation and report the exact blocker rather than pretending
it is safe.

0.3. Execution ownership

Ainun is responsible for coordinating the complete workflow:

1.  Repository and infrastructure audit.
2.  Architecture mapping.
3.  Implementation planning based on actual code.
4.  Kotlin application changes.
5.  Rust backend changes.
6.  Database and migration changes.
7.  API contract and synchronization changes.
8.  Automated tests.
9.  APK build and validation.
10. Backend build and validation.
11. Git commit and push.
12. Release creation and artifact publication.
13. Server backup and deployment.
14. Production health checks.
15. Final report with commit, release, deployment and test evidence.

Do not report a push, release, migration or deployment as successful
unless the corresponding tool or command has actually completed
successfully.

====================================================================== 1.
PROJECT AUDIT BEFORE IMPLEMENTATION
======================================================================

Before changing code, inspect the complete project and establish the
real architecture.

1.1. Android audit

Inspect:

-   Gradle files and plugin versions.
-   Kotlin version and Android Gradle Plugin version.
-   Application ID and namespace.
-   Minimum and target SDK.
-   Compose or XML/View-based UI architecture.
-   Navigation implementation.
-   ViewModel and state-management conventions.
-   Dependency injection framework.
-   Networking library and API client.
-   Local persistence technology.
-   Image loading and upload implementation.
-   Authentication and token storage.
-   Existing localization resources.
-   Existing theme and design tokens.
-   APK signing and build variants.
-   Existing tests and lint configuration.

Do not migrate XML to Compose, or Compose to XML, solely because a
sample uses a different UI framework. Follow the established
architecture unless there is a concrete technical reason to change it.

1.2. Rust backend audit

Inspect:

-   Cargo workspace and crate structure.
-   Rust edition and compiler version.
-   HTTP framework (Axum, Actix Web, or existing framework).
-   Async runtime.
-   Database driver and ORM/query layer.
-   Authentication middleware.
-   Authorization and role model.
-   API route organization.
-   Error-handling conventions.
-   Configuration and secret management.
-   Logging and tracing.
-   Background workers and scheduled jobs.
-   Existing tests.
-   Docker and deployment setup.
-   Reverse proxy and TLS configuration.

Do not add a second HTTP framework or database abstraction without a
demonstrated need.

1.3. Database and infrastructure audit

Identify:

-   Database engine and exact version.
-   Current schema and migration history.
-   Production and development database separation.
-   Existing user and transaction records.
-   Backup method and last verified backup.
-   Database connection configuration.
-   Object/file storage.
-   Server operating system.
-   Service manager or container orchestration.
-   Reverse proxy and TLS termination.
-   Domain names and DNS configuration.
-   Firewall rules.
-   Monitoring and log locations.
-   Deployment and rollback procedure.

Never assume a database is empty or that a local schema matches
production.

1.4. Produce an architecture inventory

Create or update documentation such as:

docs/architecture/system-overview.md docs/architecture/android.md
docs/architecture/backend.md docs/architecture/database.md
docs/architecture/api-contracts.md docs/operations/deployment.md
docs/operations/rollback.md

The documentation must describe the actual implementation, not an
imaginary architecture.

======================================================================
2. NAMING CONVENTIONS AND PROJECT STRUCTURE
======================================================================

Use one consistent naming system across Kotlin, Rust, SQL, API routes,
JSON fields, environment variables, events, migrations and deployment
resources.

Do not use arbitrary abbreviations, inconsistent capitalization, mixed
languages in identifiers or development-only labels in user-facing
content.

2.1. General naming rules

-   Use English for source-code identifiers, database identifiers, API
    fields, logs and internal technical documentation.
-   Use Azerbaijani, Russian and English only for localized user-facing
    text.
-   Use descriptive names that communicate the entity’s purpose.
-   Avoid ambiguous names such as data, info, item, manager, helper or
    common unless their scope is obvious.
-   Do not expose internal database identifiers as display labels.
-   Do not encode mutable business rules in table or class names.
-   Use stable identifiers for entities and separate localized display
    strings.
-   Keep names consistent across all layers where the same concept is
    represented.

2.2. Kotlin naming

Use standard Kotlin conventions:

-   Packages: lowercase, usually grouped by feature and layer.
-   Classes, interfaces, objects and enum types: UpperCamelCase.
-   Functions and properties: lowerCamelCase.
-   Constants: UPPER_SNAKE_CASE where appropriate.
-   Boolean properties: is/has/can/should prefixes where meaningful.
-   Composable functions: UpperCamelCase.
-   State classes: feature-specific name ending in UiState or State.
-   ViewModels: feature-specific name ending in ViewModel.
-   Repositories: feature-specific name ending in Repository.
-   Use cases: meaningful verb phrase ending in UseCase where the
    project uses use cases.

Example:

com.qosul.app/ core/ network/ database/ navigation/ designsystem/
security/ common/ feature/ profile/ data/ domain/ presentation/ rewards/
data/ domain/ presentation/ coupons/ data/ domain/ presentation/ quests/
data/ domain/ presentation/ settings/ data/ domain/ presentation/

Illustrative Kotlin:

package com.qosul.app.feature.profile.presentation

data class ProfileUiState( val isLoading: Boolean = false, val
displayName: String = ““, val biography: String =”“, val avatarUrl:
String? = null, val errorMessage: String? = null )

class ProfileViewModel( private val profileRepository: ProfileRepository
) : ViewModel() { // Adapt constructor injection and lifecycle behavior
to the actual project. }

This is an example of naming and separation, not a requirement to
duplicate an existing ProfileViewModel.

2.3. Rust naming

Use standard Rust conventions:

-   Crates and modules: snake_case.
-   Functions and variables: snake_case.
-   Structs, enums and traits: UpperCamelCase.
-   Constants and statics: UPPER_SNAKE_CASE.
-   Error types: descriptive names ending in Error where appropriate.
-   Database model names: consistent with the chosen ORM or query layer.

Example module layout:

src/ main.rs app/ mod.rs config.rs state.rs api/ mod.rs routes.rs
errors.rs auth/ mod.rs authentication.rs authorization.rs profile/
mod.rs handlers.rs service.rs repository.rs models.rs rewards/ mod.rs
handlers.rs service.rs repository.rs models.rs coupons/ mod.rs
handlers.rs service.rs repository.rs qr_tokens.rs quests/ mod.rs
handlers.rs service.rs repository.rs database/ mod.rs migrations.rs

The actual layout may differ if the existing project uses a
well-structured workspace. Avoid splitting every trivial function into a
separate file.

2.4. SQL naming

Recommended conventions:

-   Tables: plural snake_case, for example users, profiles,
    coin_transactions.
-   Columns: singular snake_case, for example user_id, created_at,
    is_active.
-   Primary keys: id.
-   Foreign keys: referenced_entity_id, for example user_id, coupon_id.
-   Indexes: idx_
    _.
-   Unique constraints: uq_
    _.
-   Check constraints: chk_
    _.
-   Foreign-key constraints: fk_
    _.
-   Boolean fields: is_active, is_verified, is_redeemed.
-   Timestamps: created_at, updated_at, deleted_at.
-   Expiration: expires_at.
-   Stable external identifiers: public_id or a UUID-based id, as
    appropriate.

Do not create a separate users table for every feature. Reference the
canonical user record through foreign keys.

2.5. API naming

Use versioned, resource-oriented routes.

Recommended:

GET /api/v1/profile PATCH /api/v1/profile POST /api/v1/profile/avatar
POST /api/v1/profile/cover

GET /api/v1/wallet GET /api/v1/wallet/transactions

GET /api/v1/quests POST /api/v1/quests/{quest_id}/claims

GET /api/v1/rewards/ads/eligibility POST /api/v1/rewards/ads/claims

GET /api/v1/coupons POST /api/v1/coupons/{coupon_id}/claims POST
/api/v1/coupon-redemptions/{token}/redeem

Use HTTP methods consistently. Do not put actions in query parameters or
create inconsistent route names such as /getWallet, /walletData and
/coinInfo for the same resource.

2.6. JSON field naming

Use lowerCamelCase in JSON unless the existing API contract has a
different established convention.

Example:

{ “userId”: “uuid”, “coinBalance”: 42, “updatedAt”:
“2026-12-12T10:00:00Z” }

Kotlin may map JSON fields using serialization annotations. Rust may use
serde rename rules. Do not change JSON field names without updating the
API contract and client together.

2.7. Environment variables

Use UPPER_SNAKE_CASE with a consistent project prefix where useful.

Examples:

QOSUL_DATABASE_URL QOSUL_REDIS_URL QOSUL_JWT_ISSUER QOSUL_STORAGE_BUCKET
QOSUL_PUBLIC_BASE_URL QOSUL_LOG_LEVEL

Secrets must be supplied through the deployment secret manager or
protected environment configuration. A committed .env.example may
contain placeholder values only.

2.8. Migration naming

Use ordered, immutable migration names.

Examples:

0001_create_users.sql 0002_create_profiles.sql
0003_create_coin_wallets.sql 0004_create_coin_transactions.sql
0005_create_quests.sql 0006_create_coupon_redemptions.sql

If the existing migration tool uses timestamps or another format, retain
its convention.

Never edit a migration that has already been applied to a shared or
production database. Create a new forward migration instead.

2.9. User-facing names versus internal names

Keep internal identifiers separate from localized titles.

Example:

Internal key: quest_profile_avatar Azerbaijani title: Profil şəklini
əlavə et Russian title: Добавить фото профиля English title: Upload a
profile picture

Internal key: coupon_two_games_7_azn Azerbaijani title: 7 AZN-ə 2 oyun

Never use a localized title as a database primary key. Titles can
change; identifiers should remain stable.

======================================================================
3. ANDROID KOTLIN ARCHITECTURE AND CODE EXAMPLES
======================================================================

All examples in this section are illustrative. Ainun must adapt them to
the actual project, dependencies, Kotlin version, UI framework and
existing conventions.

3.1. State ownership

Use a clear single direction of data flow:

User interaction -> ViewModel event -> Use case or repository ->
API/data source -> Result -> ViewModel StateFlow -> UI rendering

Do not let UI components directly modify database records or coin
balances.

Illustrative state:

data class WalletUiState( val balance: Long = 0, val transactions: List
= emptyList(), val isLoading: Boolean = false, val errorMessage: String?
= null )

3.2. Repository contract

interface WalletRepository { fun observeWallet(): Flow suspend fun
refreshWallet(): Result suspend fun getTransactions( page: Int,
pageSize: Int ): Result<List> }

The implementation may use Retrofit, Ktor Client, Room, SQLDelight or
the existing network/database stack. Do not introduce a new library
without checking the current dependencies.

3.3. Profile validation

Illustrative word counting:

fun countWords(value: String): Int = value.trim() .split(Regex(“\s+”))
.count { it.isNotBlank() }

fun validateBiography(value: String): Boolean = countWords(value) <= 80

This is a simple example. Ainun must decide how punctuation, Unicode
whitespace, emoji and locale-specific tokenization should be handled in
the actual application.

3.4. ViewModel state updates

Illustrative Kotlin:

class ProfileViewModel( private val repository: ProfileRepository ) :
ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    fun saveBiography(value: String) {
        if (countWords(value) > 80) {
            _uiState.update {
                it.copy(errorMessage = "Biography cannot exceed 80 words.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }

            val result = repository.updateBiography(value)

            _uiState.update { current ->
                when {
                    result.isSuccess -> current.copy(
                        biography = value,
                        isSaving = false
                    )
                    else -> current.copy(
                        isSaving = false,
                        errorMessage = "Unable to update biography."
                    )
                }
            }
        }
    }

}

The displayed error must be localized in the real application. The
repository must return typed errors rather than relying only on generic
strings.

3.5. API DTO separation

Do not use one data class simultaneously as:

-   A database entity.
-   An API request.
-   An API response.
-   A UI model.
-   A domain model.

Separate these representations when their responsibilities differ.

Illustrative DTO:

@Serializable data class UpdateProfileRequest( val displayName: String,
val biography: String, val universityId: String?, val socialLinks: List
)

The server must validate the request again. Client-side validation
improves usability but is not a security boundary.

3.6. Navigation state

Persist navigation using the navigation framework’s supported
saved-state mechanism. Do not store an entire navigation back stack in
arbitrary preferences unless the framework requires it.

Illustrative preference model:

data class NavigationPreference( val selectedDestination: String )

The actual navigation destination must be checked against a whitelist of
valid destinations before restoration.

3.7. Secure token storage

Use the project’s supported secure token storage approach. Where
appropriate, protect encryption keys with Android Keystore and avoid
plain-text token persistence.

Illustrative interface:

interface SecureSessionStore { suspend fun saveAccessToken(token:
String) suspend fun readAccessToken(): String? suspend fun
clearSession() }

The implementation must handle refresh tokens, token rotation, logout
and expiration according to the authentication provider’s protocol.

3.8. Image upload

Use a multipart upload or a signed object-storage upload flow, depending
on the existing infrastructure.

Illustrative request model:

data class ImageUploadResult( val objectKey: String, val publicUrl:
String?, val contentType: String, val sizeBytes: Long )

Validate file size, MIME type and actual file content on the backend. Do
not trust the extension supplied by the device.

3.9. UI component naming

Examples:

ProfileHeader ProfileAvatar ProfileCover ProfileEditScreen
SocialLinkSelector UniversitySelector WalletBalanceCard QuestCategoryTab
QuestTaskItem CouponCard DynamicQrDialog LanguageSelectorDialog
ThemeSelectorDialog

Use existing naming conventions if the project already has equivalent
components. Do not create a second component with the same purpose.

======================================================================
4. RUST BACKEND ARCHITECTURE AND CODE EXAMPLES
======================================================================

All Rust snippets are reference examples. Ainun must adapt error types,
framework extractors, database transactions, serialization,
authentication middleware and dependency versions to the actual backend.

4.1. Layer separation

Recommended request flow:

HTTP handler -> Authentication and authorization -> Input validation ->
Domain service -> Repository/database transaction -> Typed response ->
HTTP response

Handlers should remain thin. Business rules belong in services or domain
logic, not scattered across route handlers.

4.2. Typed domain models

Illustrative Rust:

use serde::{Deserialize, Serialize}; use uuid::Uuid;

#[derive(Debug, Clone, Serialize, Deserialize)] #[serde(rename_all =
“camelCase”)] pub struct WalletResponse { pub user_id: Uuid, pub
coin_balance: i64, pub updated_at: String, }

Use a proper timestamp type such as chrono::DateTime or
time::OffsetDateTime if supported by the project. The string above is
only a compact DTO illustration.

4.3. Typed service errors

Illustrative Rust:

#[derive(Debug, thiserror::Error)] pub enum RewardError {
#[error(“Reward is not available”)] NotEligible,

    #[error("Reward has already been claimed")]
    AlreadyClaimed,

    #[error("Advertisement verification failed")]
    VerificationFailed,

    #[error("Database operation failed")]
    Database,

}

Map internal errors to safe API responses. Do not expose SQL statements,
stack traces, secret values or internal infrastructure details to
clients.

4.4. Service and repository separation

Illustrative Rust:

pub struct RewardService { repository: R, }

impl<R: RewardRepository> RewardService { pub fn new(repository: R) ->
Self { Self { repository } }

    pub async fn claim_verified_reward(
        &self,
        user_id: Uuid,
        provider_event_id: &str,
    ) -> Result<WalletResponse, RewardError> {
        // Verify provider evidence.
        // Execute an atomic database transaction.
        // Enforce cooldown and idempotency.
        // Return the authoritative wallet state.
        todo!("Adapt to the project's database and ad provider")
    }

}

The todo! marker is intentional. This is an architectural example, not
production-ready reward code.

4.5. Authentication context

The authenticated user ID must come from trusted server-side
authentication middleware, not from an arbitrary userId supplied in the
request body.

Illustrative handler shape:

async fn get_wallet( authenticated_user: AuthenticatedUser, state:
AppState, ) -> Result<Json, ApiError> { let wallet = state
.wallet_service .get_wallet(authenticated_user.user_id) .await?;

    Ok(Json(wallet))

}

Adapt the extractor and state types to the existing framework.

4.6. Atomic coin transactions

A reward claim must update the wallet and insert its transaction record
atomically.

Illustrative SQL transaction:

BEGIN;

SELECT id, balance FROM coin_wallets WHERE user_id = :user_id FOR
UPDATE;

– Validate eligibility and idempotency before granting.

UPDATE coin_wallets SET balance = balance + :reward_amount, updated_at =
NOW() WHERE user_id = :user_id;

INSERT INTO coin_transactions ( id, user_id, transaction_type, amount,
created_at ) VALUES ( :transaction_id, :user_id, ‘quest_reward’,
:reward_amount, NOW() );

COMMIT;

The actual implementation must use parameterized queries, database
constraints and the transaction API of the selected Rust database
library.

4.7. Idempotency

Use an idempotency key or a unique provider event ID for operations that
may be retried.

A repeated request must return the original result or a clear
already-processed response. It must not grant the reward twice.

Illustrative request:

#[derive(Deserialize)] #[serde(rename_all = “camelCase”)] pub struct
ClaimRewardRequest { pub idempotency_key: Uuid, pub provider_event_id:
String, }

The server must validate that the key belongs to the authenticated user
and the intended operation.

4.8. QR token generation

Use cryptographically secure random bytes, not timestamps or predictable
coupon metadata.

Illustrative Rust:

use rand::RngCore;

pub fn generate_redemption_token() -> String { let mut bytes = [0_u8;
32]; rand::thread_rng().fill_bytes(&mut bytes); hex::encode(bytes) }

Adapt the random-number generator to the project’s dependency versions
and security policy. Use a suitable operating-system-backed
cryptographic RNG. Store a hash of the token when practical, rather than
the raw token.

The QR payload should contain only the opaque token or a controlled
redemption URI. The server resolves the token to its coupon, user,
expiry and status.

4.9. QR redemption transaction

The redemption service must:

-   Authenticate the venue operator or authorized scanner.
-   Hash and locate the token.
-   Verify token expiry.
-   Verify coupon status.
-   Verify venue and coupon association.
-   Verify the user claim.
-   Lock the relevant redemption record.
-   Reject previously redeemed tokens.
-   Mark the redemption as completed atomically.
-   Write an audit event.
-   Return a safe result.

Two simultaneous scans must not both succeed.

4.10. Configuration

Load secrets from environment or a secret manager.

Illustrative Rust configuration:

#[derive(Clone)] pub struct AppConfig { pub database_url: String, pub
public_base_url: String, pub environment: String, }

Do not hardcode real connection strings, signing secrets, API keys or
passwords in Rust source files.

======================================================================
5. DATABASE MODEL, RELATIONSHIPS AND DATA INTEGRITY
======================================================================

5.1. Canonical identity

Use one canonical user identity across the application.

A user should not receive separate unrelated IDs in the profile, wallet,
quests and coupon systems.

Recommended relationship:

users.id ├── profiles.user_id ├── coin_wallets.user_id ├──
coin_transactions.user_id ├── user_quests.user_id ├──
coupon_claims.user_id ├── user_preferences.user_id └──
user_sessions.user_id

All foreign keys must reference the canonical users.id or the
corresponding canonical entity.

5.2. Example schema

The following SQL is illustrative and must be adapted to the actual
database engine, UUID strategy, migration tool and existing schema.

CREATE TABLE profiles ( user_id UUID PRIMARY KEY REFERENCES users(id),
display_name VARCHAR(80), biography TEXT NOT NULL DEFAULT ’’,
avatar_object_key TEXT, cover_object_key TEXT, university_id UUID
REFERENCES universities(id), created_at TIMESTAMPTZ NOT NULL DEFAULT
NOW(), updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW() );

CREATE TABLE coin_wallets ( user_id UUID PRIMARY KEY REFERENCES
users(id), balance BIGINT NOT NULL DEFAULT 0 CHECK (balance >= 0),
updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW() );

CREATE TABLE coin_transactions ( id UUID PRIMARY KEY, user_id UUID NOT
NULL REFERENCES users(id), transaction_type VARCHAR(40) NOT NULL, amount
BIGINT NOT NULL, related_entity_id UUID, idempotency_key UUID NOT NULL,
created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(), UNIQUE (user_id,
idempotency_key) );

CREATE TABLE coupon_redemptions ( id UUID PRIMARY KEY, coupon_id UUID
NOT NULL REFERENCES coupons(id), user_id UUID NOT NULL REFERENCES
users(id), token_hash TEXT NOT NULL UNIQUE, status VARCHAR(24) NOT NULL,
expires_at TIMESTAMPTZ NOT NULL, redeemed_at TIMESTAMPTZ, created_at
TIMESTAMPTZ NOT NULL DEFAULT NOW() );

Ainun must review whether the actual system needs additional
constraints, composite keys, tenant or venue relationships, soft
deletion, row-level security or partitioning.

5.3. Balance consistency

The wallet balance and transaction ledger must never silently diverge.

Choose and document one authoritative model:

-   Transaction ledger as the financial source of truth, with wallet
    balance as a transactionally maintained projection; or
-   Wallet balance plus an immutable transaction ledger, updated
    atomically.

Never allow direct client-side balance edits.

Provide reconciliation queries or scheduled checks to detect
inconsistencies.

5.4. Data deletion and retention

Define retention rules for:

-   User profile data.
-   Uploaded images.
-   Authentication records.
-   Reward transactions.
-   Coupon redemption history.
-   Audit logs.
-   Security events.

Account deletion must follow the actual privacy and legal requirements.
Financial-like audit records may need controlled retention or
anonymization rather than unconditional deletion.

======================================================================
6. APK, BACKEND AND DATABASE SYNCHRONIZATION
======================================================================

This section is mandatory. The Android application, backend and database
must operate as one coordinated system with clearly defined ownership.

6.1. System of record

The backend and database are authoritative for all shared business data.

Android is a client. It may keep a local cache for speed and offline
display, but it must not become the authority for:

-   User identity.
-   Account roles.
-   Coin balance.
-   Reward eligibility.
-   Quest completion.
-   Ad cooldown.
-   Coupon claim status.
-   QR redemption status.
-   Email verification status.
-   Administrative permissions.

6.2. Data flow

Normal read flow:

Android APK -> HTTPS API request -> Rust authentication middleware ->
Rust service -> Database query -> Rust response -> Android repository ->
ViewModel StateFlow -> UI update

Normal write flow:

User action -> Kotlin ViewModel -> Repository -> HTTPS API request ->
Rust authentication and validation -> Database transaction -> Commit ->
API response -> Android local cache update -> UI refresh

The UI must not display a sensitive operation as successful before the
backend confirms it.

6.3. Local cache

Use the existing local database technology if one is already
established.

Possible choices include Room or SQLDelight, depending on the project.

Local cache may contain:

-   Last successfully fetched profile.
-   User preferences.
-   Cached quest catalog.
-   Cached coupon catalog.
-   Wallet snapshot for display.
-   Pagination state.
-   Non-sensitive UI state.

The local wallet snapshot is display-only. It must be reconciled with
the backend after reconnecting.

6.4. Sync metadata

For synchronized records, consider fields such as:

-   id
-   created_at
-   updated_at
-   server_version
-   deleted_at, where soft deletion is required

Use UTC timestamps. Do not rely on device time for reward eligibility,
coupon expiry or other security-sensitive rules.

6.5. Conflict resolution

Define conflict rules per entity.

Examples:

Profile: - Server validates and stores the accepted profile. - The
latest valid server response becomes the canonical state. - Avoid
blindly overwriting newer server data with stale cached data.

User preferences: - A preference may be updated optimistically if the
operation is reversible. - Resolve conflicts using a documented
last-write or version-based policy.

Coin wallet: - Server wins unconditionally. - Never merge local coin
balances.

Quest completion: - Server validates completion and reward
eligibility. - Duplicate claims are idempotently rejected or return the
original result.

Coupon redemption: - Server transaction is authoritative. - A
client-side QR display does not mean redemption has occurred.

6.6. Version-based synchronization

For mutable records, use server versions or updated_at values with a
stable conflict policy.

Illustrative API response:

{ “data”: { “userId”: “uuid”, “coinBalance”: 42 }, “meta”: {
“serverVersion”: 18, “serverTime”: “2026-12-12T10:00:00Z” } }

Do not assume timestamps alone solve every concurrency problem. Use
database constraints and explicit version checks for critical writes.

6.7. Offline operation

Offline support must be conservative.

Allowed examples: - View previously cached profile details. - Browse
cached quest and coupon information. - Change a local theme
preference. - Draft non-sensitive profile edits for later submission if
the product supports it.

Not allowed as final success: - Granting coins offline. - Confirming
event attendance offline. - Completing ad rewards offline. - Redeeming
coupons offline. - Marking QR tokens as redeemed offline. - Changing
administrator roles offline.

Queue safe operations only. Each queued operation should have a unique
operation ID, retry policy and server-side idempotency handling.

6.8. Authentication and session synchronization

The APK must attach the current access token to protected API requests.

The backend must validate the token and derive the user identity from
trusted claims.

When the token expires:

1.  Attempt the supported refresh flow.
2.  Retry the original request only when safe.
3.  If refresh fails, clear the local session.
4.  Return the user to the appropriate authentication screen.
5.  Do not lose unrelated local preferences.

Logout must invalidate or revoke server-side sessions where supported.

6.9. API compatibility between APK and backend

Maintain an explicit API compatibility policy.

-   Version endpoints, not every internal function.
-   Keep backward compatibility during staged releases.
-   Do not deploy a backend response that breaks currently installed APK
    versions.
-   Add optional fields before making them mandatory.
-   Use additive schema changes first.
-   Remove old API behavior only after supported client versions have
    migrated.
-   Include minimum supported app version information when necessary.

6.10. Database migration and deployment order

Use an expand-and-contract migration strategy.

Safe typical sequence:

1.  Back up the database.
2.  Apply backward-compatible schema additions.
3.  Deploy backend code that supports old and new representations.
4.  Deploy the new APK.
5.  Monitor client adoption and server behavior.
6.  Migrate or backfill existing records.
7.  Remove obsolete schema only after compatibility is verified.

Do not release an APK that requires a database column or endpoint that
has not been deployed.

Do not remove an old endpoint while existing released APKs still depend
on it.

6.11. Realtime updates

Use the existing realtime mechanism if available. Otherwise, decide
whether polling, server-sent events or WebSockets are justified.

Realtime updates may be useful for: - Wallet changes. - Quest status. -
Coupon availability. - Administrative updates.

Do not add realtime infrastructure for every field without a real
product need.

6.12. Sync observability

Record safe diagnostic metadata:

-   Request ID.
-   User ID or privacy-safe internal reference.
-   API version.
-   Client application version.
-   Operation type.
-   Response status.
-   Duration.
-   Sync result.

Never log access tokens, passwords, raw QR tokens, private profile
content or other secrets.

======================================================================
7. API CONTRACT AND VERSIONING
======================================================================

7.1. Shared contract

Define API request and response schemas centrally, preferably through
OpenAPI or the project’s established contract format.

The Kotlin DTOs and Rust response models must follow the same contract.

7.2. Standard response

Illustrative response:

{ “data”: {}, “meta”: { “requestId”: “uuid” }, “error”: null }

Illustrative error:

{ “data”: null, “meta”: { “requestId”: “uuid” }, “error”: { “code”:
“REWARD_COOLDOWN_ACTIVE”, “message”: “Reward is not available yet.” } }

Do not expose internal Rust error names or database messages as public
API text.

7.3. Error codes

Use stable machine-readable error codes.

Examples:

AUTH_TOKEN_EXPIRED AUTH_FORBIDDEN PROFILE_VALIDATION_FAILED
PROFILE_IMAGE_TOO_LARGE REWARD_COOLDOWN_ACTIVE REWARD_ALREADY_CLAIMED
QUEST_NOT_ELIGIBLE COUPON_EXPIRED COUPON_ALREADY_REDEEMED
QR_TOKEN_INVALID QR_TOKEN_EXPIRED RATE_LIMIT_EXCEEDED
API_VERSION_UNSUPPORTED

The APK maps these codes to localized messages.

7.4. API contract tests

Add tests that verify: - Required response fields. - JSON naming. -
Status codes. - Error codes. - Authentication requirements. - Backward
compatibility. - Nullability and optional fields.

======================================================================
8. AINUN’S REPOSITORY, GIT AND RELEASE RESPONSIBILITIES
======================================================================

8.1. Repository inspection

Identify all repositories involved:

-   Android APK repository.
-   Rust backend repository.
-   Infrastructure/deployment repository, if separate.
-   Database migration location.
-   Documentation repository, if separate.

Do not assume everything is in one repository. Map dependencies and
release order.

8.2. Branch strategy

Follow the repository’s existing branch strategy where possible.

If no strategy exists, use a simple model:

-   main: stable production code.
-   feature/: isolated implementation work.
-   fix/: targeted bug fixes.
-   release/: release preparation when needed.

Avoid creating unnecessary branches for trivial changes.

8.3. Commit naming

Use clear commit messages.

Examples:

feat(profile): add cover image upload feat(rewards): enforce server-side
ad cooldown feat(coupons): implement dynamic QR redemption
refactor(navigation): preserve selected destination fix(sync): prevent
duplicate reward submissions db(migrations): add coupon redemption token
hash chore(release): prepare Android 1.4.0

Adapt to existing repository conventions.

8.4. Change grouping

Keep related changes logically grouped.

A database migration, backend service and Android feature may require
coordinated commits or pull requests. Document the deployment dependency
between them.

Do not combine unrelated formatting changes with critical database
changes if doing so makes review and rollback difficult.

8.5. Push requirements

After implementation and tests:

-   Check git status.
-   Review the diff.
-   Ensure no secrets or local artifacts are included.
-   Run formatting and lint.
-   Run tests.
-   Commit the intended changes.
-   Push to the configured remote.
-   Verify the remote branch contains the commit.

Never force-push shared branches unless explicitly required by the
repository workflow and safe to do so.

8.6. APK build

Use the project’s actual Gradle tasks and signing configuration.

Typical illustrative commands:

./gradlew clean ./gradlew test ./gradlew lint ./gradlew assembleRelease

These commands are examples only. Ainun must inspect the Gradle project
and use the correct tasks and build variants.

Requirements:

-   Build the intended release variant.
-   Verify package/application ID.
-   Verify versionName and versionCode.
-   Verify signing configuration.
-   Verify manifest permissions.
-   Verify min/target SDK.
-   Verify API base URL points to the intended environment.
-   Inspect APK output.
-   Install and smoke-test the APK where an emulator or device is
    available.
-   Do not publish a debug build as a production release.

Never commit keystore files or signing passwords.

8.7. Versioning

Use a consistent version scheme.

Example:

versionName = “1.4.0” versionCode = 10400

This is illustrative. Follow the current project’s versioning policy and
Android versionCode constraints.

Document the relationship between: - APK version. - Backend release
version. - Database schema version. - API version.

These versions are related but do not need to be identical.

8.8. Release creation

Ainun must create the release in the configured release platform when
credentials and permissions are available.

Release should include:

-   Version and tag.
-   APK artifact.
-   Release notes.
-   Main feature changes.
-   Bug fixes.
-   Known limitations.
-   Minimum supported Android version.
-   Backend compatibility notes.
-   Database migration notes where relevant.

Verify that the uploaded artifact is the same artifact that passed
validation.

8.9. Release notes

Use clear user-facing release notes. Do not include internal secrets,
server addresses, database details or exploit-sensitive implementation
information.

======================================================================
9. SERVER DEPLOYMENT AND PRODUCTION CHANGES
======================================================================

9.1. Pre-deployment checks

Before server changes:

-   Identify the production host and service.
-   Confirm the deployment directory.
-   Confirm the active backend version.
-   Inspect service status.
-   Inspect disk and memory capacity.
-   Verify database connectivity.
-   Verify backup availability.
-   Check TLS and reverse-proxy configuration.
-   Confirm required environment variables exist.
-   Review pending migrations.
-   Identify rollback steps.

9.2. Backup

Back up: - Database. - Backend configuration. - Deployment manifests. -
Relevant uploaded files or object-storage metadata. - Current release
identifier.

Verify that the backup is readable and that its location is known.

A backup on the same disk is not sufficient protection against disk
loss. Use the project’s configured external backup destination where
available.

9.3. Backend deployment

A typical deployment sequence:

1.  Build the Rust backend for the target platform.
2.  Run tests.
3.  Produce the release artifact or container image.
4.  Transfer or publish the artifact.
5.  Apply backward-compatible database migrations.
6.  Update the service/container.
7.  Restart or reload the backend.
8.  Check service health.
9.  Inspect logs.
10. Run API smoke tests.
11. Confirm the deployed commit and version.

Illustrative service commands only:

sudo systemctl status qosul-api sudo systemctl restart qosul-api sudo
journalctl -u qosul-api -n 100 –no-pager

Ainun must inspect the actual service name and deployment method before
running commands. Do not assume systemd if the project uses Docker
Compose, Kubernetes or another supervisor.

9.4. Database migrations

-   Use the project’s migration tool.
-   Apply migrations in order.
-   Check migration status.
-   Verify constraints and indexes.
-   Verify row counts where relevant.
-   Run post-migration integrity checks.
-   Do not manually edit production data to hide migration failures.
-   Do not mark a failed migration as successful without fixing the
    underlying state.

9.5. Reverse proxy and TLS

When API routes or deployment ports change:

-   Update reverse proxy configuration.
-   Validate configuration syntax.
-   Preserve TLS.
-   Preserve existing domain routing.
-   Avoid exposing database or internal service ports publicly.
-   Reload configuration safely.
-   Verify HTTPS endpoints.

9.6. Health checks

Implement a liveness endpoint and a readiness endpoint where
appropriate.

Illustrative routes:

GET /health/live GET /health/ready

Liveness checks whether the process is functioning.

Readiness checks whether the service can safely accept requests,
including required dependencies.

Do not expose secrets, database URLs or detailed internal diagnostics in
public health responses.

9.7. Post-deployment verification

Verify:

-   Backend process is running.
-   HTTPS API responds.
-   Database connection works.
-   Authentication works.
-   Profile retrieval works.
-   Wallet retrieval works.
-   Quest catalog loads.
-   Coupon catalog loads.
-   QR validation rejects invalid tokens.
-   Existing users can still sign in.
-   Logs show no new critical errors.
-   Monitoring reports healthy status.

Use safe test accounts and test coupons. Never generate real user
rewards during smoke tests unless the test is explicitly isolated.

9.8. Rollback

Maintain a rollback plan for: - Backend artifact. - Container image. -
Application configuration. - Reverse proxy configuration. - Database
migration.

Prefer forward-compatible schema changes so backend rollback remains
possible.

Do not automatically roll back a database migration if doing so would
destroy data. Use a tested corrective migration or restore procedure.

======================================================================
10. CI/CD AUTOMATION
======================================================================

10.1. Continuous integration

For every relevant change, run:

Android: - Gradle compilation. - Unit tests. - Lint. - Relevant UI
tests. - Release build verification.

Rust: - cargo fmt –check. - cargo clippy. - cargo test. - cargo build
–release.

Database: - Migration validation. - Schema consistency checks. -
Integration tests.

The exact pipeline must match the repository’s tooling.

10.2. Continuous deployment

Separate deployment environments:

-   Development.
-   Staging.
-   Production.

Do not use production credentials in pull-request workflows.

A production deployment should require: - Successful CI. - Valid release
artifact. - Successful migration checks. - Correct environment
selection. - Backup readiness. - Health verification.

Ainun is authorized to complete the release and deployment workflow
using the connected project resources. If a platform requires an
unavailable credential, approval or external action, report the exact
missing capability and finish every other safe step.

10.3. Artifact integrity

Record: - Git commit SHA. - Release tag. - APK checksum. - Backend
artifact or image digest. - Database migration version. - Deployment
timestamp.

This allows the deployed system to be traced to exact source code.

======================================================================
11. TESTING MATRIX AND RELEASE GATES
======================================================================

11.1. Kotlin tests

Test: - Biography word count. - Profile form validation. - ViewModel
state transitions. - Repository success and failure. - Token expiration
handling. - Navigation restoration. - Localization rendering. - Theme
persistence. - Upload retry behavior. - Offline cache behavior.

11.2. Rust tests

Test: - Authentication and authorization. - Reward eligibility. -
Cooldown boundary. - Duplicate idempotency key. - Concurrent reward
claims. - Wallet transaction atomicity. - Quest completion validation. -
Referral abuse prevention. - QR token expiration. - QR replay
prevention. - Concurrent redemption. - API error mapping.

11.3. Database tests

Test: - Foreign-key constraints. - Unique constraints. - Transaction
rollback. - Migration from the current production schema. - Data
preservation. - Index behavior for important queries. - Wallet
reconciliation. - Concurrent writes.

11.4. End-to-end tests

Verify complete user flows:

Profile: APK edit -> API -> Rust service -> database -> API response ->
APK refresh.

Reward: Advertisement completion -> provider verification -> Rust
service -> database transaction -> wallet response -> APK balance
refresh.

Quest: Quest action -> backend validation -> transaction -> completion
state -> APK update.

Coupon: Coupon claim -> token creation -> QR display -> authorized scan
-> backend validation -> atomic redemption -> APK status update.

Release: Commit -> CI -> APK build -> release artifact -> backend
deployment -> health check.

11.5. Release gates

Do not release if: - Android release build fails. - Rust tests fail. -
Critical migration checks fail. - Existing user data is at risk. -
Authentication is broken. - Wallet consistency fails. - QR redemption
can be replayed. - Production health checks fail. - Secrets are detected
in the release or repository.

======================================================================
12. CONFIGURATION, ENVIRONMENTS AND SECRET MANAGEMENT
======================================================================

12.1. Environment separation

Maintain separate configuration for development, staging and production.

Never let a debug APK accidentally point to production unless explicitly
intended and protected.

12.2. Configuration ownership

Document which values are: - Build-time Android configuration. - Runtime
backend configuration. - Database configuration. - Infrastructure
configuration. - Third-party provider configuration.

12.3. Secrets

Examples of secrets that must never be committed:

-   Database passwords.
-   JWT signing keys.
-   OAuth client secrets.
-   Advertisement provider secrets.
-   Object-storage credentials.
-   SSH private keys.
-   Android signing keystore passwords.
-   QR signing or encryption keys, if used.

Use secret managers or protected deployment variables.

Rotate any secret that has been accidentally committed or exposed.
Removing it from the latest commit alone does not make an exposed secret
safe.

======================================================================
13. MONITORING, LOGGING AND OPERATIONAL MAINTENANCE
======================================================================

13.1. Structured logging

Use structured logs with: - Timestamp. - Severity. - Service name. -
Request ID. - Operation. - Safe entity reference. - Error code. -
Duration.

Do not log passwords, tokens, raw QR payloads or unnecessary personal
information.

13.2. Metrics

Monitor: - API latency. - Error rates. - Request volume. - Database
connection health. - Database query latency. - Reward claim failures. -
Duplicate claim attempts. - Coupon redemption failures. - Upload
failures. - Backend memory and CPU. - Disk usage. - Service restarts.

13.3. Alerts

Create alerts for: - Backend unavailable. - Database unavailable. -
Repeated migration failures. - Abnormal reward claim volume. - Wallet
reconciliation mismatch. - Disk space approaching critical levels. -
High API error rate. - Repeated QR replay attempts.

13.4. Operational documentation

Maintain: - Deployment instructions. - Rollback instructions. - Backup
and restore instructions. - Environment variable reference. - Database
migration procedure. - Incident response notes. - Release history.

======================================================================
14. FINAL EXECUTION CHECKLIST FOR AINUN
======================================================================

Ainun must treat the previous specification and this extension as one
unified engineering task.

STAGE A — DISCOVERY [ ] Inspect Android repository. [ ] Inspect Rust
backend repository. [ ] Inspect database and migrations. [ ] Inspect
infrastructure and production server. [ ] Identify connected Git and
release platforms. [ ] Document actual architecture. [ ] Identify
existing code that should be reused.

STAGE B — DESIGN [ ] Define naming conventions. [ ] Define API
contracts. [ ] Define database ownership and relationships. [ ] Define
synchronization rules. [ ] Define reward policy and exceptions. [ ]
Define deployment order. [ ] Define rollback strategy.

STAGE C — IMPLEMENTATION [ ] Refactor Android UI and navigation. [ ]
Refactor profile and settings. [ ] Implement localization and themes. [
] Implement Kotlin repositories and ViewModels. [ ] Refactor Rust
handlers and services. [ ] Implement secure reward processing. [ ]
Implement quest validation. [ ] Implement dynamic QR redemption. [ ]
Implement database migrations. [ ] Implement APK/backend
synchronization. [ ] Implement logging and monitoring.

STAGE D — VALIDATION [ ] Run Kotlin tests. [ ] Run Android lint. [ ]
Build release APK. [ ] Run Rust formatting. [ ] Run Rust Clippy. [ ] Run
Rust tests. [ ] Run database migration tests. [ ] Run API contract
tests. [ ] Run integration tests. [ ] Run end-to-end critical flows. [ ]
Verify existing data is preserved.

STAGE E — REPOSITORY DELIVERY [ ] Review all changes. [ ] Remove
temporary files and secrets. [ ] Commit changes. [ ] Push to configured
remote. [ ] Verify pushed commit. [ ] Create version tag. [ ] Create
release. [ ] Upload validated APK artifact. [ ] Publish release notes.

STAGE F — PRODUCTION DELIVERY [ ] Back up database and configuration. [
] Verify backup. [ ] Apply compatible database migrations. [ ] Deploy
Rust backend. [ ] Update server configuration if required. [ ]
Reload/restart the correct services. [ ] Verify HTTPS and reverse proxy.
[ ] Run health checks. [ ] Run production smoke tests. [ ] Verify logs
and monitoring. [ ] Record deployed commit and versions. [ ] Confirm
rollback readiness.

STAGE G — FINAL REPORT [ ] List implemented features. [ ] List modified
repositories. [ ] Provide commit hashes. [ ] Provide release tag and
release link. [ ] Provide APK artifact location. [ ] State backend
deployment version. [ ] State database migration version. [ ] State
server deployment result. [ ] List tests that passed. [ ] List tests
that failed or could not run. [ ] Disclose remaining limitations. [ ]
Confirm whether production health checks passed.

======================================================================
15. FINAL DELIVERY DIRECTIVE
======================================================================

Do not interpret this specification as a request to merely generate
example code or propose an architecture.

Ainun is authorized to carry out the implementation across the available
project resources, including the Android APK, Rust backend, database,
API contracts, deployment configuration and production server.

The Kotlin and Rust examples are illustrative references only. Inspect
the real codebase and adapt every implementation to the project’s actual
architecture, dependency versions, database engine, naming conventions
and deployment environment.

Do not blindly copy sample code. Do not create duplicate infrastructure.
Do not replace working components without a clear reason. Do not break
compatibility with already-installed APK versions. Do not sacrifice
existing user data for implementation convenience.

The Android application, backend and database must be treated as one
coordinated system:

-   Kotlin owns the client experience and local presentation state.
-   Rust owns trusted business logic and server-side validation.
-   The database owns durable shared records and transactional
    integrity.
-   The API contract connects the application and backend.
-   Synchronization keeps client caches consistent with
    server-authoritative state.
-   CI/CD validates and distributes the exact tested artifacts.
-   Ainun coordinates implementation, repository delivery, release and
    server deployment.

The task is complete only after the changes have been implemented,
tested, pushed to the configured repositories, released with the correct
APK artifact, deployed to the authorized server and verified in the
target environment.

A final report must distinguish clearly between: - Completed and
verified. - Completed but not production-deployed. - Blocked by
unavailable access or credentials. - Not implemented. - Failed
validation.

Never claim that a release was published, a commit was pushed, a
migration was applied or a server was updated unless there is direct
execution evidence.

FINAL OBJECTIVE: Deliver a fully refactored, synchronized, secure,
maintainable and production-ready Qoşul ecosystem, preserving existing
user data and functionality while implementing every approved
requirement across Android, Rust, database and infrastructure.

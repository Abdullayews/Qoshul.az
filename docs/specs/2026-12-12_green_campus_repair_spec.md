GREEN CAMPUS / QOŞUL — COMPLETE PRODUCT REPAIR, REDESIGN AND BACKEND IMPLEMENTATION SPECIFICATION
Version: Consolidated implementation brief
Language: English
Target: An AI software-engineering agent with access to the Android/Kotlin application, Rust backend, database, deployment environment, and existing project files.

======================================================================
0. PRIMARY INSTRUCTION: INSPECT FIRST, THEN IMPLEMENT
======================================================================

You are responsible for implementing the requirements below in the existing product. Do not merely describe what should be done, produce mockups, or provide a checklist and stop. Inspect the existing repository, application architecture, database schema, API contracts, server logs, and current UI before changing anything.

The current application contains recurring UI bugs, inconsistent state handling, broken or slow backend requests, incorrect labels, layout problems, and incomplete features. Some bugs appear to disappear temporarily and then return. Fix their underlying causes rather than applying superficial visual patches.

Before implementation:
1. Map the existing Android application architecture, Kotlin modules, Rust services, database tables, API routes, authentication flow, state management, and deployment configuration.
2. Identify the source of truth for every field. Do not create duplicate sources of truth.
3. Reproduce each reported issue and inspect logs/network requests where possible.
4. Check whether a feature already exists before adding another implementation.
5. Preserve existing user data and perform safe, versioned database migrations. Never wipe production data to make a migration easier.
6. Make changes in small, testable stages. Add regression tests for every recurring bug.
7. Do not claim that a feature works until it has been built and tested end-to-end.

Use Kotlin for Android UI, client-side state, networking, validation, local caching, and platform integrations. Use Rust for backend business logic, API endpoints, authorization, database transactions, scheduled jobs, and server-side validation. Adapt every code example in this document to the actual project structure, naming conventions, libraries, and database schema. The examples are reference patterns, not files that must be copied blindly.

The AI agent has authorized access to the application and server. Use that access responsibly: inspect before changing, back up relevant configuration/data, keep secrets out of source control, and do not expose credentials in logs or responses.

IMPORTANT DATA RULE:
There must be no fake or hard-coded user-generated, event, venue, partner, reservation, coupon, profile, wallet, or AI-personalization data in production UI. These must come from the backend/database. Static UI labels, localization strings, design tokens, enum definitions, and safe defaults are allowed. “No static data” means no hard-coded business/user records pretending to be real records.

======================================================================
1. GLOBAL DESIGN SYSTEM, RESPONSIVENESS AND LAYOUT
======================================================================

1.1 Consistent design system
- Establish shared design tokens for spacing, typography, corner radii, elevation, borders, icon sizes, and theme colors.
- Reuse the same components for equivalent controls across Home, Events, Map, Profile, Chat, Wallet, and Settings.
- Fix inconsistent margins and paddings systematically. Do not add one-off offsets to hide layout defects.
- Respect Android density-independent units (dp) and scalable text units (sp). Do NOT change the physical device DPI or force a 600-DPI display setting. The requested “600 DPI” should be interpreted as a request for denser, better-fitting layouts. Achieve that with responsive dp/sp sizing, constraints, adaptive widths, and correct text wrapping. Never alter the user's system display density.
- Test on narrow and wide screens, different font scales, and both light and dark themes.
- No text should be clipped, overlap another component, or be truncated with ellipses when the full label can reasonably fit.
- Avoid excessive blank space, especially between section headings, cards, filters, and the bottom navigation bar.

1.2 Dropdown and anchored selection behaviour
A recurring problem is that selection controls open huge dialogs or full-screen surfaces in the middle of the screen. Replace these with compact anchored dropdown/bottom-anchored mini-panels:
- Open the selection panel directly beneath or visually attached to the control that triggered it.
- The panel must overlay content rather than pushing the layout or moving the selected control.
- It must not cover the bottom navigation bar.
- It must adapt its position if there is insufficient room below the anchor.
- Support scrolling inside the panel when the options exceed available height.
- Dismiss on selection, outside tap, Back, or Escape where applicable.
- Preserve the selected value and scroll position when appropriate.
- Use the same interaction pattern for event creation, category/subcategory, venue, duration, participation fee, accommodation, map filters, and other comparable selectors.
- Do not use a giant full-screen dialog for a small choice.

1.3 Reusable Android Compose/Kotlin pattern
Adapt this illustrative pattern to the app's actual UI toolkit. If the project uses XML views, implement the equivalent anchored PopupWindow/BottomSheet behaviour without changing the app's architecture unnecessarily.

```kotlin
@Composable
fun <T> AnchoredChoice(
    label: String,
    value: T?,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    Box {
        OutlinedButton(onClick = { expanded = !expanded }) {
            Text(value?.let(optionLabel) ?: label)
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 280.dp)
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}
```

Use stable keys for dynamic lists and avoid rebuilding the entire screen when a single selection changes.

======================================================================
2. HOME SCREEN: RESTORE THE PREVIOUS INFORMATION ARCHITECTURE
======================================================================

Restore the Home screen to the version/structure that existed before the recent changes that removed or replaced sections. Do not delete the Home screen's original content and then invent unrelated sections.

- Inspect Git history, previous commits, backups, or the earlier implementation to identify the exact previous Home layout.
- Restore the original “people suitable for you”/recommended people area, the Partners section, and the other original centre/venue-related content that was removed or replaced.
- Restore the original names and information hierarchy wherever the old implementation provides them.
- Display actual available places/venues and relevant people. Do not show empty or misleading placeholder records as if they were real.
- When a user taps a venue, show its details, available events, and whether reservation is possible.
- Clearly distinguish a venue reservation from an event registration.
- The Home page must not be redesigned from memory if the original source can be recovered from Git history.

“Add” button:
- Match its background, border, text, and icon color to the same neutral grey style used by the adjacent comparable button.
- Remove the unwanted green appearance. Use the actual shared design token rather than an approximate manually selected color.

Selection/expansion controls:
- Replace the large central popup with the compact anchored panel described in Section 1.2.
- For the control currently showing “Offline” (or its equivalent), reveal two compact sliding/expanding options directly underneath the control. The options should overlay the content and appear above it, not relocate the original control.
- Apply the same interaction to the city selector and other similar controls.
- Avoid unpredictable animations or controls that sometimes open and sometimes fail.

Home refresh:
- Refresh must not run indefinitely.
- Show a short loading state, enforce request timeouts, support cancellation, and prevent duplicate simultaneous refresh calls.
- Use conditional requests/ETags or a last-updated cursor where appropriate.
- Refresh only the data that is stale; do not reload the entire application.
- On failure, retain the last successful data and show a useful retry message.
- Add backend timing logs and client-side request tracing to identify slow endpoints.

======================================================================
3. EVENT CREATION, EVENT DETAILS AND EVENT DISCOVERY
======================================================================

3.1 Event creation form
- Keep the existing duration, date/time, venue, accommodation, work/participation, and participation-fee fields where they are useful.
- Make all compact choice fields use anchored dropdown panels, not large central dialogs.
- Keep the current image and short-video upload area, but improve its reliability and presentation.
- Fix the upload/server error that currently returns HTTP 400. Inspect the exact request body, multipart field names, content type, file size, MIME type, authentication, and backend validation response. Do not suppress the 400 or blindly retry an invalid request.
- Return structured validation errors from Rust and display the relevant message next to the affected Kotlin input.
- Support image/video preview, progress, retry, cancellation, and clear upload failure states.
- Ensure the image/video area does not disappear or fail to render after selecting a file.
- Fix the inconsistent horizontal/side-to-side movement or shifting that currently occurs in this area.

3.2 Natural-language event assistant
The assistant should understand event details written as a normal message and populate the event form:
- If the user writes “today at 18:00”, resolve the date using the user's configured timezone and set the corresponding date and time fields.
- Use the current local date/time from the user's configured timezone, not an arbitrary server timezone.
- If the user writes a duration, copy it into the duration field.
- If the user specifies a venue, category, participation fee, accommodation, or other supported field, populate those fields too.
- Show the extracted values for review before final submission. Never silently publish an event based on an uncertain interpretation.
- Ask a concise clarification only for ambiguous or missing required values.
- Preserve manually edited fields if the user later changes an unrelated field.
- Parse natural-language input on the backend or through a well-defined AI service, then return structured JSON. Do not make fragile UI-only keyword replacements.

Illustrative data contract:

```json
{
  "date": "2026-12-12",
  "start_time": "18:00",
  "timezone": "Asia/Baku",
  "duration_minutes": 120,
  "venue_id": null,
  "category_id": null,
  "participation_fee": null,
  "accommodation": null,
  "confidence": 0.94,
  "needs_confirmation": false
}
```

3.3 Event date strip
- The horizontal date selector under the category heading must have the same height and visual dimensions as the neighbouring controls.
- It must scroll horizontally by touch/drag from left to right and right to left.
- Users must be able to reach every day in the displayed month, including dates after the initially visible range (for example, dates after the 18th).
- Do not add previous/next arrow buttons. Use natural horizontal scrolling.
- Use a LazyRow/RecyclerView horizontal list with stable date keys and proper scroll state.
- The selected day must remain visually clear.
- Keep the date strip aligned with the rest of the filter row.

3.4 Event labels and category layout
- Event names and labels must be readable. Do not replace meaningful names with “…” simply because the layout is poorly sized.
- Use wrapping, adaptive width, or a two-line layout where appropriate.
- Fix the subcategory margin/spacing issue and align it with the category selector.
- Make the event title and item search area remain as currently designed where it is already working.
- Remove the slogan “Together safer and more beautiful” (and equivalent translated copies) completely from the Events menu. Do not repeat this slogan throughout the app.

======================================================================
4. MAP SCREEN: FILTERS, OVERLAYS, THEMES AND SPACING
======================================================================

4.1 Counts and empty states
- Correct the counts for venues, events, and people. Do not show “0 venues, 0 events, 3 people” unless those values are genuinely returned by the backend.
- Fix the incorrect person/record currently appearing in the map.
- Ensure count values are derived from the same filtered dataset used to render map pins.
- Empty states should be accurate and localized.

4.2 Layout and bottom navigation
- Reduce the excessive gap between the map content/empty-state message and the bottom navigation bar.
- Use a deliberate margin similar to the spacing between a category heading and its category content.
- Keep enough clearance so the message does not overlap the navigation bar.
- Apply the same spacing logic to “Only friends are visible” and other map status messages.
- In light mode, “Only friends are visible” must use a light-theme surface and readable light-theme text. It must not retain a dark background.
- Its blur/scrim must not extend over or blur the bottom navigation bar.

4.3 Map filter panel and map controls
The upper filter container includes people, events, venues, tours, categories, distance, “open now”, discounts, and related filters.
- Place the map control buttons (such as locate/follow user and recenter map) dynamically below the entire filter container.
- Do not give these buttons a fixed screen coordinate. Their vertical position must follow the actual measured height of the filter container.
- If the filter container expands or wraps to another line, the controls must move down automatically.
- The map controls must never overlap the filter container.
- Remove the unexplained horizontal line and the extra empty card/container underneath the category and distance controls.
- Distance options must be exactly: 1 km, 3 km, 5 km, 10 km, and Everywhere.
- Category selection and distance selection should be clear, compact, and anchored.
- Keep the map usable while filters are open.

4.4 Map style in all themes
- The current dark map style is visually unsuitable. Rebuild it to match the same visual language as the light map, but with a properly darkened version for dark mode.
- Light mode: use the existing light map's geographic detail and marker hierarchy.
- Dark mode: use the same map structure, roads, labels, landmarks, and marker styles, with a coherent dark palette. Do not replace the map with an abstract or nearly blank background.
- AMOLED: use a genuinely black/dark background while preserving readable roads, labels, boundaries, and pins.
- Test light, dark, and AMOLED independently.
- The “Only friends are visible” surface, map controls, filters, and markers must all adapt to the selected theme.

4.5 Exact coordinates and distance
- Store precise latitude/longitude coordinates in the backend for venues and user location where the product's permissions and consent allow it.
- Use precise server-side coordinates for distance calculation, geospatial filtering, and navigation-related features.
- Do not display raw exact coordinates as ordinary profile text.
- Apply explicit location permission and visibility rules. A user's precise location must not be exposed to other users without clear consent and an authorized feature requiring it.
- Remove the inaccurate explanatory sentence claiming that precise coordinates are never used. Replace it with accurate, localized privacy wording describing the actual behaviour.
- Distance filters must calculate from real coordinates, not hard-coded distances or approximate placeholder values.

======================================================================
5. CHAT, GROUPS, MESSAGES AND NOTIFICATIONS
======================================================================

5.1 Preserve the originating tab
- If the user opens Chats while currently on Profile, pressing Back from Chats must return to Profile, not Home.
- Preserve the previous tab/navigation destination in navigation state.
- Do not hard-code Back to Home.
- Handle nested navigation and process recreation using saved navigation state.

5.2 Search and chat screen copy
- In the “Search users or groups” field, remove “(first or last name)” from the placeholder. Keep a concise search hint.
- Remove the promotional “Snap Shot”/one-time photo explanatory message from the chat screen.
- Keep the “Write a note” feature.

5.3 Create a group
- Implement actual group creation, not a local-only UI placeholder.
- Remove the explanatory subtitle saying that the group is unrelated to events and is for direct conversations with friends.
- Group name label must be “Group name”.
- Helper text: “A–Z, 0–9, underscore (_) and hyphen (-)”.
- Allow letters A–Z, digits, underscore, and hyphen. Both underscore and hyphen must work.
- Validate the name consistently on Android and Rust.
- Do not reject a valid hyphen because of a mismatched client/server regular expression.
- Display name label should simply be “Display name”.
- About field label should simply be “About”. Do not add “optional” to the visible label.
- Keep the About field optional in validation.
- “Cancel” should dismiss/return without creating anything.
- Show a useful connection/backend error if creation fails, not a generic unexplained failure.

Suggested shared validation rule:

```regex
^[A-Za-z0-9_-]{3,32}$
```

Adjust length constraints to the existing product rules, but keep the accepted character set identical in Kotlin and Rust.

Kotlin example:

```kotlin
private val groupNameRegex = Regex("^[A-Za-z0-9_-]{3,32}$")

fun validateGroupName(value: String): Boolean =
    groupNameRegex.matches(value)
```

Rust example:

```rust
pub fn validate_group_name(value: &str) -> bool {
    let value = value.trim();
    (3..=32).contains(&value.len())
        && value.bytes().all(|c| {
            c.is_ascii_alphanumeric() || c == b'_' || c == b'-'
        })
}
```

5.4 Group creation API pattern
Use authenticated user identity from the server session. Never trust a client-supplied owner ID.

Rust/Axum-style reference:

```rust
#[derive(serde::Deserialize)]
pub struct CreateGroupRequest {
    pub name: String,
    pub display_name: String,
    pub about: Option<String>,
}

pub async fn create_group(
    auth: AuthenticatedUser,
    State(state): State<AppState>,
    Json(input): Json<CreateGroupRequest>,
) -> Result<Json<GroupResponse>, ApiError> {
    let name = input.name.trim();

    if !validate_group_name(name) {
        return Err(ApiError::validation(
            "name",
            "Use 3–32 characters: A–Z, 0–9, underscore or hyphen."
        ));
    }

    if input.display_name.trim().is_empty() {
        return Err(ApiError::validation("display_name", "Display name is required."));
    }

    let group = state.groups
        .create_for_user(auth.user_id(), name, input.display_name.trim(),
                         input.about.as_deref())
        .await?;

    Ok(Json(GroupResponse::from(group)))
}
```

Kotlin client reference:

```kotlin
@Serializable
data class CreateGroupRequest(
    val name: String,
    val displayName: String,
    val about: String? = null
)

suspend fun createGroup(request: CreateGroupRequest): Result<Group> =
    runCatching { groupApi.createGroup(request) }
```

Adapt DTO naming/serialization to the actual API. Add database uniqueness constraints and transaction-safe membership creation.

5.5 Notification read/unread state
- Fix the bug where notifications are marked “read” merely because the user navigates to or passes through the screen.
- A notification should become read only when the intended read action occurs, according to the product's chosen interaction (for example, opening the notification detail or explicitly marking it read).
- “Mark all as read” must update every eligible notification on the backend and refresh the UI from the returned state.
- Correct the case where all notifications appear read but unread indicators remain, or vice versa.
- Use a single canonical state in the database: `read_at` nullable timestamp, or an equivalent consistent model. Avoid independent booleans that drift out of sync.
- Make the operation idempotent.
- Use optimistic UI only with rollback on failure.
- Speed up the notification screen transition/scroll animation. Remove the large blank gap that appears during scrolling.
- Keep animation duration short and consistent with the rest of the application.

Rust-style update pattern:

```rust
pub async fn mark_notification_read(
    auth: AuthenticatedUser,
    Path(notification_id): Path<Uuid>,
    State(state): State<AppState>,
) -> Result<StatusCode, ApiError> {
    state.notifications
        .mark_read_for_user(notification_id, auth.user_id(), Utc::now())
        .await?;
    Ok(StatusCode::NO_CONTENT)
}
```

The repository query must include both notification ID and authenticated owner ID. A user must never be able to mark another user's notification as read.

======================================================================
6. AI ASSISTANT: NAME, CONTEXT, MEMORY AND PERSONALIZATION
======================================================================

6.1 Naming
- Rename the assistant entry from “Qoşa Köməkçi” to “Qoşa AI”.
- Use uppercase Latin “AI”, not a Cyrillic or Azerbaijani lookalike character.
- Keep the robot icon if it is already part of the design.

6.2 Conversation context within a session
- The assistant must remember earlier messages during the current app session.
- Do not greet the user as if the conversation has restarted after every message.
- Maintain a bounded conversation context/cache per authenticated user and conversation.
- Persist messages according to the product's privacy and retention policy. The current-session context must work even if long-term conversation retention is disabled.
- Use a token/message budget and summarize older messages when the context becomes too large.
- Clear or expire temporary session context on logout/session expiration, as appropriate.
- Never mix the context of two different users or conversations.

6.3 User profile/memory
- Create a structured, user-specific personalization record in the database, based only on appropriate conversation signals and user-approved data.
- Store useful preferences and stable interaction patterns, not speculative psychological diagnoses or sensitive inferences.
- Allow users to inspect, edit, reset, or disable personalization.
- Keep user profile memory separate from raw chat transcripts.
- Enforce per-user authorization for every read/write.
- Do not infer or persist sensitive personal attributes.
- Avoid treating a temporary statement as a permanent personality trait.
- Include timestamps, source, confidence, and expiry/review metadata for inferred preferences.

6.4 Training and response behaviour
Provide a substantial system prompt/knowledge base for the assistant covering:
- The app's real features, event/venue/reservation rules, wallet and Qoşul Coin rules, safety guidance, profile settings, and supported actions.
- Correct Azerbaijani, English, and Russian responses.
- Clear, concise answers; ask for clarification when a request is ambiguous.
- Do not invent users, venues, events, reservations, balances, or database results.
- Do not claim that an action succeeded until the backend confirms it.
- Handle profanity calmly and professionally; do not escalate or imitate abusive language.
- Explain uncertainty honestly.
- Use structured tool calls for real application actions.
- Distinguish suggestions from confirmed records.
- Respect user privacy and permissions.
- Remember current-session context and relevant user-approved profile preferences.

Do not “train” a model by stuffing arbitrary personal data into a prompt. Use a versioned system prompt plus retrieval from approved app documentation and authorized user memory. Keep the system prompt separate from user messages.

6.5 Greeting and time-of-day
- Until a personalization-based greeting is available, choose a greeting using the user's local timezone, with four periods: morning, afternoon, evening, and night.
- Use Asia/Baku when the user has selected Baku as their timezone; otherwise use their configured timezone.
- Do not use a fifth generic “all times” greeting.
- Once the user's display name is known, it may be included in the greeting.
- The greeting avatar must be the current user's own profile picture, not the application's logo.
- Do not hard-code a name such as “Night”. Any display name must come from the authenticated user's database profile.

======================================================================
7. PROFILE SCREEN AND PROFILE EDITING
======================================================================

7.1 Profile header
Rebuild the profile header with the following structure:
- A wide cover/banner image at the top.
- The user's circular profile image overlapping or visually connected to the lower-left area of the cover.
- The user's display name and username beneath/near the avatar.
- Bio and education line, including examples such as “Computer Engineering” and the university name, in the same compact hierarchy.
- A single Edit button on the left and a Settings button on the right.
- Do not include follow, profile-view, friend-add, or other social buttons that are not part of this product.
- Remove irrelevant activity/status text such as “No changes since December 11” or video-related status messages.
- Do not add a second profile action menu in place of Settings.

7.2 Banner/cover image behaviour
- The cover image must continue behind the status-bar/header area where appropriate.
- Use a smooth dark-to-transparent or theme-aware gradient fade at the lower edge of the banner, blending into the profile content.
- Do not use a blur effect that abruptly stops halfway through the image.
- The transition should be a continuous gradient/fade, not a hard rectangular blur boundary.
- The profile avatar and cover must be independently changeable.
- Both image changes must upload to the backend/storage and persist after app restart.

7.3 Profile image and cover controls
- Add a small circular camera icon overlay at the lower-right corner of the profile avatar. Tapping it opens image selection/camera options.
- Add a camera icon on the cover image for changing the cover.
- Use concise labels: “Choose profile photo” and “Choose cover photo”.
- Allow selection from existing built-in avatars as an alternative to uploading a photo.
- Do not label built-in avatars as “brand”.
- Remove redundant explanatory copy such as “The profile header background appears on the card”.
- Display user-friendly names for cover themes in the app. Internal database identifiers such as “Night City” or “Friends Baku” may remain internal identifiers, but must be mapped to clear localized display labels.

7.4 Profile fields and styling
- Name and surname fields should use the same rounded white input-card style.
- Bio must use the same rounded input style rather than a visually unrelated square block.
- Bio limit: 80 words. Show a live word counter at the bottom-right of the bio input. Remove the unnecessary “appears on your profile bio card” explanation.
- Make the “None” option use the same visual style and background treatment as the other options, including “Here to make friends”.
- Keep the current selection style for the existing preference/interest selector where it already works.
- Social link labels should show only the platform name: Instagram, TikTok, Telegram, etc.
- Put the username directly beneath the name/surname area, not in a separate distant section.
- The visible field label should simply be “Username”. Remove the “for search” explanation.
- Keep username styling consistent with the name/surname inputs.
- Fix all inconsistent spacing between profile fields.

7.5 University selection
- Include all officially recognized universities in Azerbaijan in the university selector.
- Include an “Other” option at all times.
- Research and maintain the list from an authoritative official source. Do not invent institutions.
- Store stable university IDs separately from display names.
- Support Azerbaijani, English, and Russian localized names where available.
- The list should be data-driven and updateable without an app release.

7.6 Languages
- Remove the “Native language level” field and its “not selected” companion row entirely.
- Keep a Languages section where users can add one or more languages and select proficiency if the existing product requires it.
- Persist language selections through the backend.

7.7 Profile sections order
Reorder profile content as follows:
1. Profile information / interests.
2. City.
3. Languages.
4. Reservations.
5. Coupons.
6. XP Card.
7. Tasks.
8. Meetings, posts, answers, friends, and other activity/statistics cards at the end.
Move the large meetings/posts/answers/friends/activity card to the bottom instead of placing it above profile information.
Within the information section, show interests such as birdwatching, swimming, hiking, and similar interests first.

7.8 Personality test
- Change “if interests exist” to “when interests are available” (localized naturally).
- Correct capitalization in the phrase referring to “yours”; use lowercase where grammatically appropriate.
- Correct the result description to say that the result appears on the profile, not “your profile” if the current sentence is grammatically wrong.
- Remove the sentence “The result completes the profile” if it duplicates the main explanation; retain only the concise useful description.
- Remove the instruction saying that the next question appears immediately and that users cannot go back.
- Add a reliable Back/Exit flow:
  - From the questionnaire, the exit action returns to the personality-test introduction/information screen.
  - Pressing Back again returns to the Profile screen.
  - The user must never become trapped in the test.
- Preserve the existing question typography where it is already good.
- Make answer selection and question progression deterministic and testable.

======================================================================
8. WALLET, QOŞUL COIN, XP CARD, COUPONS AND TASK REWARDS
======================================================================

8.1 Distinguish the two balances
- Qoşul Coin belongs to the restaurant/venue reward and redemption system, not simply to the user's general account balance.
- XP Card is associated with the user's account and progression.
- Do not conflate Qoşul Coin and XP.
- Remove the nonexistent “Khankendi Coin” concept completely.
- Do not describe Qoşul Coin as having a generic account-level balance if the actual business rule assigns it to a restaurant/venue.
- Remove obsolete explanatory copy such as “Qoşul Coin has no expiry” if it is misleading or redundant.
- Do not show a QR short storage identifier such as `qsh_sit_cup_03` to ordinary users.

8.2 Daily rewards and streak rewards
Reduce excessive daily coin rewards. The revised reward values are:

| Action | Reward |
|---|---:|
| Upload profile photo | 3 coins |
| Add body height/weight information | 5 coins |
| Verify email address | 5 coins |
| Open the app each day | 3 coins |
| Complete a 7-day streak | 10 coins |
| View and join an event | 10 coins |
| Win a new match | 3 coins |
| Write an event review | 3 coins |
| Attend two events in a week | 20 coins |
| Verify attendance at a real-world event | 5 coins |
| Invite a friend | 30 coins |
| Submit a voice request | 15 coins |
| Use a reservation | 10 coins |

Additional rules:
- Remove phone-number verification rewards and phone verification flows. Email verification replaces phone verification.
- The 7-day streak reward is the only streak milestone that grants 10 coins. It should be the final item in the streak progression.
- Other daily/ordinary reward actions must not exceed 3 coins unless explicitly listed above.
- “New Match” must retain the word “Match” in English if that is the intended product label. Do not translate “Match” into an unrelated Azerbaijani word.
- Sort reward tasks from the lowest reward to the highest reward within each category/heading, not from highest to lowest.
- Apply this ascending order independently to Daily, Advanced, and every other reward category.
- Do not show the English label “Novice”. Show only the Azerbaijani equivalent “Başlanğıc”.
- Under each reward heading, make the ascending reward order clear.
- Ensure rewards are granted server-side exactly once per qualifying action. Do not trust a client request that simply claims a user completed a task.
- Add idempotency keys and unique database constraints to prevent duplicate rewards.

8.3 XP Card advertisement reward
- The “Watch” action must launch a real rewarded advertisement, not simply add points.
- Integrate a supported ad provider only after confirming the app's ad account/configuration and platform requirements.
- If ad integration credentials or approval are missing, clearly report what setup is required; do not simulate an ad or grant rewards without verification.
- Grant the XP reward only after the ad provider confirms a completed rewarded-ad event using a server-verifiable callback/SSV mechanism where supported.
- Limit the reward to once per calendar day per user, using the user's configured timezone or a clearly defined server-side daily boundary.
- The daily reward is +5 XP (not Qoşul Coin), unless the existing XP rules explicitly define another unit.
- Display the daily limit clearly.
- Prevent replay, duplicate callback, and client-side reward forgery.
- Fix the margin between the advertisement card and the adjacent Qoşul Coin card. They must not overlap or touch awkwardly.

8.4 Coupon model and purchase flow
Rebuild the coupon section around a clear purchase model:
1. A user browses available coupons.
2. Each coupon shows a human-readable benefit/value, required coin cost, eligible venue/restaurant, terms, and validity.
3. The user purchases a coupon using an eligible Qoşul Coin balance/venue allocation.
4. The backend performs the purchase atomically and records the transaction.
5. A unique QR redemption token is generated for the purchased coupon.
6. The user opens the QR screen and presents it to authorized staff/admin.
7. The admin scans and validates the token.
8. The backend atomically marks the coupon as redeemed/used and records who redeemed it and when.
9. The user's screen updates to “Used”/“İstifadə olundu” and the QR cannot be reused.
10. Keep used coupon records for 30 days, then automatically purge or archive them according to retention rules. Do not delete active/unredeemed coupons.

Coupon UI:
- Replace poor internal labels such as “City Venue 01”, “Seed Venue 03”, or database fixture names with proper user-facing benefit names.
- A coupon should be named by its benefit/value, for example “10% discount coupon” or “Free drink coupon”, based on real backend configuration.
- Do not invent a benefit not present in the database.
- The user-facing section should clearly separate “Available coupons”, “My coupons”, “Purchase”, and “Show QR”.
- Keep the QR code larger so another phone can scan it reliably.
- Show the QR prominently at the top of the QR screen.
- Hide internal short codes and storage identifiers from users.
- Remove the unnecessary explanation about a six-digit code beneath the QR.
- Do not add a manual “Confirmed” button for users if redemption is intended to be confirmed by the admin scan.
- Keep the coupon card collapsible. Tapping it once expands it; tapping it again collapses it. This must work repeatedly and predictably.
- Remove the obsolete Khankendi Coin wording and related rules.

Suggested database concepts (adapt to existing schema):
- coupon_definitions
- user_coupon_purchases
- coupon_redemptions
- wallet_transactions
- venue_coin_allocations
- ad_reward_claims
- task_reward_claims

A coupon purchase must use a database transaction:
- Verify authenticated user.
- Verify coupon is active and available.
- Verify the user has the required eligible coin allocation.
- Lock or atomically decrement the balance.
- Create the purchase and unique redemption token.
- Record a ledger transaction.
- Commit all operations together or roll back all of them.

8.5 Reservation and venue relationship
- Reservations are related to real events/venues and must display the actual event/venue name.
- Fix missing names in “My Reservations”. The reservation card must show the event/venue profile image, event/venue name, date, and relevant status.
- Use a two-line or adaptive layout where needed; do not show an image and date with no title.
- Remove internal QR identifier text from the reservation screen.
- Increase the QR size for reliable scanning.
- Keep the “I will not attend” / cancellation notification flow if it already works.
- Explain the reservation lifecycle in the implementation and make it explicit in the UI: reservation requested, confirmed, cancelled, attended/used, or expired, as appropriate.
- A venue detail page must tell the user whether reservations are available and how to make one.
- Distinguish event registration from reserving a table/place at a venue.
- Reservation refresh must be fast and incremental, not a long-running full reload.
- Add indexes for user_id, event_id/venue_id, status, and relevant date fields.
- Use pagination and return only fields needed by the screen.

======================================================================
9. PROFILE EDIT AND SETTINGS
======================================================================

9.1 Edit profile
- Use the same header/banner style as the main profile.
- Profile photo camera control must be attached to the avatar, and cover camera control attached to the cover.
- Include “Choose from existing avatars” as a clear alternative.
- Do not use an oversized “Upload image” block when a small camera icon is sufficient.
- Use a clear cover-photo label.
- Rename internal banner themes to meaningful localized labels in the UI.
- Keep name and surname fields in rounded input cards.
- Bio uses the same rounded input style and an 80-word live counter at bottom-right.
- Remove unnecessary bio helper text.
- “None” must use the same background and selection style as the other preference options.
- Keep existing good selection controls and avoid redesigning them unnecessarily.
- Social fields show platform names only.
- Username sits under name/surname and is labelled “Username”.
- Fix margins and spacing throughout.

9.2 Settings page
- Remove the unnecessary gap between “Account” and “Settings”.
- Do not repeat the user's name or city at the top of Settings.
- Keep the email and password settings separate:
  - Email section: label “Email” only; show/add/change email there.
  - Password section: show/change password only in the password section.
  - Do not show password information inside the email section.
- Remove phone verification and phone-account verification features.
- Use email verification instead.
- Keep the useful account level, invite links, and Qoşul history sections.
- Remove the Notifications section from Settings. Notification management belongs in the appropriate notification area, not duplicated in Settings.
- Remove the sentence “Exact coordinates are not shown; only approximate distance” if it does not reflect the intended implementation. The backend must store precise coordinates where permitted; privacy controls must govern who can access them.
- Keep the weekly visibility feature if it already works.
- Fix the incorrect orange notification accent. Notification badges and accents must follow the active theme's primary color.

9.3 First-meeting safety tips
- Expand the useful “First meeting tips” section with practical safety guidance.
- Keep the safety content within this section.
- Remove the separate claim that exact addresses are never shared if it contradicts the actual location feature.
- Fix spacing between “Prepare for new connections” and “Meet in a public place”.
- Keep the content concise, readable, and localized.

9.4 Blocked users
- Always show a chevron/arrow for the Blocked users navigation row.
- If the user has blocked nobody, the page must show a clear empty state: “You haven't blocked anyone.”
- If blocked users exist, show the list with an unblock action.
- Do not show a blank page.

9.5 Language selector
- The app supports exactly these initial interface languages: Azerbaijani, Russian, and English.
- Tapping Language should open a compact selection surface styled consistently with the theme selector.
- Show three clear choices: Azərbaycan dili, Русский, English.
- Selecting a language must update all UI strings consistently, including validation, empty states, notifications, and backend-provided display labels where translations exist.
- Persist the choice to the user's account and local settings.
- Do not mix languages within one screen.
- Keep “About” below “Terms and Privacy”.
- Expand and improve the Terms and Privacy content with clear, understandable rules.
- Remove the “Map data” row.
- Remove the “Switch to Turkish company account” and “Switch to Turkish company” buttons/rows entirely.

======================================================================
10. THEME AND COLOR CORRECTIONS
======================================================================

- Theme colors must come from a central token system.
- The active theme determines notification badges, highlights, buttons, selected controls, and status surfaces.
- If the selected theme is green, notification accents must be green.
- If the selected theme is yellow/gold, use the actual yellow/gold token. Do not let it drift toward brown or orange.
- Correct the yellow/gold palette so yellow remains yellow and gold remains gold; remove the muddy brown/orange appearance.
- Green theme should remain coherent and should not be unnecessarily changed.
- Light mode: use light surfaces for map status messages and cards.
- Dark mode: use the darkened counterpart of the light theme, not a completely unrelated map palette.
- AMOLED: use true/deliberate black surfaces with sufficient contrast.
- Correct the divider line beneath “Edit profile” so its color matches the intended top divider.
- Verify contrast and accessibility in all three themes.
- Never hard-code orange for notification indicators.

======================================================================
11. TASK TEXT, TYPOGRAPHY AND SMALL COPY FIXES
======================================================================

- Fix incorrect quotation mark direction and punctuation in task labels.
- Use standard opening/closing quotation marks consistently; do not use a bottom-opening quote where a normal opening quote is intended.
- Fix commas after translated labels such as “Converted” and “Discounts”.
- Review Azerbaijani, English, and Russian strings for grammar, capitalization, punctuation, and terminology consistency.
- Use one translation source per key. Do not duplicate literal strings in Kotlin screens.
- Avoid awkward mixed-language terms except where a product term is intentionally retained in English, such as “Match”, “AI”, or “XP”.
- Ensure “Qoşul Coin” is consistently named and not confused with XP.

======================================================================
12. BACKEND RELIABILITY, API CONTRACTS AND PERFORMANCE
======================================================================

12.1 HTTP 400 diagnosis
For the media upload endpoint and group creation endpoint:
- Capture the request method, route, headers (excluding secrets), content type, payload schema, and backend validation result.
- Return structured errors with stable error codes and field names.
- Ensure Kotlin and Rust agree on JSON field names, nullability, enum values, date formats, and multipart names.
- Do not return HTTP 400 for an internal server error. Use appropriate 4xx/5xx status codes.
- Never swallow the original error and replace it with a generic “Connection error” if a useful safe explanation is available.

12.2 Fast refresh and loading
- Add client request timeout and cancellation.
- Prevent duplicate refreshes with a single-flight mechanism.
- Use pagination for large collections.
- Use ETag/If-None-Match, updated_at cursors, or another suitable incremental sync strategy.
- Cache the last successful response locally and show it while refreshing.
- Do not block the entire UI while refreshing one section.
- Use loading indicators only on the affected component.
- Add request IDs and trace IDs to logs.
- Measure endpoint p50/p95 latency and database query duration.
- Add database indexes based on actual query plans.
- Do not use unbounded joins or return large nested objects for small list cards.

12.3 API consistency
- Version the API or maintain explicit compatibility for existing app versions.
- Use typed request/response DTOs shared through an OpenAPI/schema generation process where practical.
- Validate all inputs on the server even when Kotlin validates them first.
- Authenticate every private endpoint.
- Authorize access to each record by owner/role.
- Use database transactions for multi-step operations.
- Add idempotency keys for payments, coupon purchases, reward claims, reservations, and other non-repeatable operations.
- Keep secrets in environment/secret storage, never in the Android APK or repository.
- Add structured logs without passwords, access tokens, private messages, or exact user coordinates.
- Add rate limiting to authentication, AI, uploads, invitations, and QR redemption endpoints.

12.4 Kotlin networking reference
Adapt to the app's actual HTTP library (Retrofit, Ktor, OkHttp, etc.):

```kotlin
sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Failure(
        val code: String?,
        val message: String,
        val status: Int? = null
    ) : ApiResult<Nothing>
}

suspend fun <T> safeApiCall(
    block: suspend () -> T
): ApiResult<T> = try {
    ApiResult.Success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: HttpException) {
    ApiResult.Failure(
        code = parseApiErrorCode(e),
        message = parseSafeApiMessage(e),
        status = e.code()
    )
} catch (e: IOException) {
    ApiResult.Failure(
        code = "NETWORK_UNAVAILABLE",
        message = "Unable to connect. Check your connection."
    )
}
```

Do not catch and suppress CancellationException. Configure connection/read/write timeouts and retry only safe, idempotent requests.

12.5 Rust API error contract
Use one consistent JSON structure:

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Please check the highlighted fields.",
    "fields": {
      "name": "Use letters, numbers, underscore or hyphen."
    },
    "request_id": "server-generated-id"
  }
}
```

Use correct HTTP status codes:
- 400 for malformed request syntax where appropriate.
- 401 for unauthenticated.
- 403 for authenticated but unauthorized.
- 404 for missing/inaccessible resource.
- 409 for state conflicts or duplicate operations.
- 422 for well-formed requests failing semantic validation, if that is the chosen API convention.
- 429 for rate limits.
- 500/503 for server/service failures.

Do not leak SQL errors, stack traces, secrets, or internal infrastructure details to clients.

======================================================================
13. DATABASE AND SYNCHRONIZATION REQUIREMENTS
======================================================================

- Establish the database as the source of truth for profiles, settings, events, venues, reservations, coupons, reward ledgers, notifications, groups, memberships, and AI memory.
- Use stable UUID/ULID identifiers, not display names, as relational keys.
- Use foreign keys and appropriate uniqueness constraints.
- Add created_at and updated_at timestamps.
- Use soft deletion where records need recovery/audit; use scheduled cleanup only for data whose retention period has expired.
- Use migrations with rollback/recovery planning.
- Use transactions for multi-record changes.
- Ensure Kotlin local cache and Rust backend do not overwrite newer server data with stale state.
- Use server revisions/version numbers or updated_at conflict handling.
- Define conflict behaviour for offline edits.
- Sync only changed records where possible.
- Do not keep business data only in Android memory.
- Do not generate IDs or balances in the UI and pretend they were persisted.

Suggested conceptual tables (merge with existing schema rather than blindly duplicating):
- users
- user_profiles
- user_settings
- user_locations
- user_languages
- universities
- venues
- events
- event_media
- event_participants
- reservations
- groups
- group_members
- conversations
- messages
- notifications
- coupon_definitions
- user_coupon_purchases
- coupon_redemptions
- venue_coin_allocations
- wallet_transactions
- xp_accounts
- xp_transactions
- reward_definitions
- reward_claims
- ad_reward_claims
- user_ai_memory
- ai_conversation_summaries

======================================================================
14. TESTING AND ACCEPTANCE CRITERIA
======================================================================

Do not mark this work complete until all applicable checks pass.

Android/UI:
- All dropdowns open beneath/near their anchor and do not open huge central dialogs.
- Event date strip scrolls naturally across the full month with no arrow buttons.
- No text clipping in event labels, map filters, profile, or bottom navigation.
- Home content from the previous version is restored.
- Profile banner fade is continuous; avatar and cover camera controls work.
- Back from Chats returns to the originating tab.
- Personality test exits correctly.
- Group name accepts underscore and hyphen and rejects unsupported characters.
- Coupon cards expand and collapse repeatedly.
- QR codes are large enough to scan from another phone.
- Light, dark, and AMOLED themes all render correctly.
- No unwanted blur/scrim reaches the bottom navigation.
- No unexplained blank gap appears while scrolling notifications or the map.

Backend:
- Upload requests succeed for supported files and return useful validation errors for invalid files.
- Group creation persists the group and initial membership transactionally.
- Notifications are marked read only by the intended action; “mark all read” is correct and idempotent.
- Reward claims cannot be duplicated or forged from the client.
- Ad rewards are granted only after provider verification and only once per day.
- Coupon purchase decrements the correct eligible balance atomically.
- Admin QR redemption marks a coupon used exactly once.
- Used coupon records are retained for 30 days according to the retention policy.
- Reservation cards return event/venue names and images.
- Refresh requests complete within a reasonable measured target and never spin indefinitely.
- Private data is inaccessible across user accounts.

Quality:
- Add unit tests for validators, reward rules, date/time parsing, and state reducers.
- Add integration tests for group creation, notifications, reservations, coupon purchase/redemption, and ad reward callbacks.
- Add UI tests for navigation, dropdowns, theme switching, and repeated expand/collapse.
- Add regression tests for every reported intermittent bug.
- Run formatting, linting, static analysis, and the full test suite.
- Report actual test results, known limitations, and any required external credentials/configuration.

======================================================================
15. IMPLEMENTATION ORDER
======================================================================

Prioritize foundational correctness before cosmetic polish:

Phase 1 — Audit and stabilize:
- Inspect codebase and Git history.
- Reproduce HTTP 400, indefinite refresh, group creation failure, notification state bugs, and navigation restoration bug.
- Add tracing, structured errors, and safe migrations.

Phase 2 — Shared UI foundation:
- Fix design tokens, spacing, responsive sizing, theme colors, anchored dropdown component, and navigation state.
- Fix bottom navigation overlap and scrolling behaviour.

Phase 3 — Core screens:
- Restore Home.
- Repair Event creation/discovery and date strip.
- Repair Map filters, dynamic controls, map themes, and counts.
- Repair Chat/group creation and notification state.
- Repair Profile, profile editing, personality test, and Settings.

Phase 4 — Business logic:
- Implement venue/event reservation lifecycle.
- Implement coupon purchase and admin QR redemption.
- Implement XP and reward ledger.
- Integrate rewarded ads only when credentials and provider setup are available.

Phase 5 — AI:
- Implement session context, safe user-approved personalization memory, time-of-day greetings, and the versioned assistant instruction set.

Phase 6 — Verification:
- Run all automated tests.
- Test on real Android devices/emulators and a real backend environment.
- Verify database migrations and rollback strategy.
- Provide a concise implementation report listing files changed, migrations applied, endpoints added/changed, tests run, and external setup still required.

======================================================================
16. REQUIRED FINAL DELIVERY FROM THE IMPLEMENTING AI
======================================================================

At the end, provide:
1. A concise summary of implemented changes.
2. The exact Kotlin files/modules changed.
3. The exact Rust modules/routes/services changed.
4. Database migrations and schema changes.
5. API contract changes with example request/response payloads.
6. Tests executed and their actual results.
7. Any unresolved issue, with its root cause and next action.
8. Any external configuration required, especially rewarded-ad provider credentials, storage configuration, or official university data source.
9. Confirmation that existing user data was preserved.
10. Do not claim completion for any item that was not actually implemented and tested.

The code snippets in this specification are illustrative starting points. Adapt them to the real codebase and existing libraries. Do not paste duplicate, disconnected sample code into the project. Integrate the implementation cleanly, preserve existing architecture where sensible, and make the result maintainable.

END OF SPECIFICATION

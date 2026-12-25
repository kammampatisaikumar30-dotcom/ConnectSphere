# ConnectSphere final audit

25 December 2026 · Windows · OpenJDK 17 · Spring Boot 3.5.9 · Maven Wrapper 3.9.12 · MySQL 8.0.40 · H2 2.3 · headless Chromium

Tested JAR SHA-256 `A52F0B817170CDA13E9B3581C3B2D0401AA31DD453578436ACE7950A05876ACD`

## Scope and evidence

The packaged application ran on loopback with disposable MySQL schemas. The browser app connected with a schema-scoped account using the permissions in the README. The MySQL integration suite used a separate empty schema. The existing MySQL service and its databases were left alone. No seed data is part of the product.

| Area | Observed result |
| --- | --- |
| Automated suite | 11 passed, 0 failed, 0 skipped in each of two runs. Ten Spring integration tests and one isolated authentication filter test. The default run used H2 even with an unrelated SPRING_DATASOURCE_URL override. The MySQL package build applied both Flyway migrations. |
| Authentication | Registered distinct users through the UI, logged in again after restart and exercised both logout controls. The PowerShell register/login/post/feed/logout walkthrough returned the new post and a subsequent personal request returned 401. Tests checked invalid login, anonymous API and socket denial, CSRF rejection, password field exclusion, a non-plaintext stored password, duplicate handle handling and socket closure on logout. |
| Authorization | Tests denied deletion of another member’s post, ordinary member access to admin stats, a stale admin role after database revocation, reading another account’s conversation, marking someone else’s notification seen, and community posting without membership. Browser tests exercised successful administrator moderation. |
| Feed and accounts | Tested text and image posts, hashtags, literal punctuation and markup-like text, likes, comments, reply and cancel, reposting, save and unsave, removing an owned post, following and unfollowing, connection lists, group creation and membership changes. Checked profile bio, avatar, theme and privacy changes. |
| Discovery | Searched posts by hashtag and people and communities by name. Opened a trending topic. Exercised the exact 20-result boundary and a 21st item, including Previous and Next. |
| Messaging | Used separate browser contexts and observed actual STOMP message and typing frames. Sent messages in both directions and checked the sender did not display duplicates. The Java live test also sent chat through STOMP, verified online status and received a notification. |
| Notifications | Verified a four-item unread count in two sessions, one read reducing both to three and bulk read clearing both. Checked read and notification frames, category filters and the removed-post fallback. |
| Data durability | Queried rows directly in all application tables during the audit. Restarted both application and isolated MySQL server, signed back in, then checked persisted profile, photos, preferences, follows, likes, replies, bookmarks, membership, messages and notification state. Checked deleted relationships and hidden content via SQL. Repeated the browser run with an application restart on the final build. |
| UI | Tested Home, Explore, profile, notifications, chat, admin, settings, communities and bookmarks at 1366, 1024, 768, 390 and 320 CSS pixels. The script checked expected elements, failure text and horizontal document overflow. It exercised mobile menu and conversation navigation. No page exceptions, error-level console messages or HTTP responses of 400 or higher were recorded during the passing browser flows. |
| Validation | Tested a missing CSRF token, malformed JSON, blank and oversized posts, invalid page, invalid message, a reply attached to the wrong post, invalid avatar bytes, an empty UI draft and unsupported file selection. Checked photo authorization and loss of access after post removal. |
| Placeholder review | Reviewed the Thymeleaf shell, frontend event handlers, routes, controllers, schema and persistence paths. No simulated product data or intentionally inert action was found. The landscape cover and initials are design defaults. Charts and suggestions use stored data. |

## Fixes and decisions

- Replaced local-only notification increments with database counts, refresh on connection and read events after commit. A removed post’s notice now identifies the removal and opens the actor profile.
- Replaced the theme switch’s stale full-profile update with a dedicated write. Hibernate updates only changed account columns.
- Added a database role check alongside the session role, a content security policy and an in-memory limit for login and registration. The isolated test used a one-request budget and confirmed 429, Retry-After and exclusion of ordinary posts. The configured 30-request threshold was not load tested.
- Fixed accidental hashtag parsing inside escaped apostrophes, stale photo previews after invalid selections, mobile create-menu dismissal, pagination at exact boundaries and reconnect history refresh. Reconnect recovery was code-reviewed, without an induced network outage.
- Isolated tests behind TEST_DB_* properties. Added coverage for invalid inputs, permission changes, unread state and persistent privacy preferences.

## Limits

These checks cover the listed paths and data sets. They do not certify production security or verify every input, route permutation, button state or device. No penetration testing, dependency advisory scan, TLS or proxy deployment, multi-node behavior, high-load testing, real-device testing, accessibility certification or Safari/Firefox runs were performed. The browser assertions check document width and selected interactions. They cannot rule out all visual defects. Large inboxes, comment threads and notification lists currently fetch multiple pages into browser memory. Profile status is refreshed periodically in open chats. Use the deployment guidance in README.md before exposing the service publicly.

## Reproducing the browser audit

The [browser script](src/test/browser/audit.cjs) creates and modifies records, expects initially empty tables and assumes IDs 1 and 2. Use a fresh disposable database with the grants in the [README](README.md). Do not run this against a shared instance. Run Maven tests separately, using H2 or another disposable database.

1. Package as documented. Start the jar with DB_URL pointing at the disposable browser database. Append `--server.address=127.0.0.1 --server.port=18475`. Wait for startup.
2. In a second PowerShell window at the project root, with Node.js and Chromium installed, run the following commands. Set CHROME to the installed browser executable if the example path differs.

```powershell
npm.cmd install --prefix target/audit --ignore-scripts --no-audit --no-fund playwright-core@1.60.0
$env:NODE_PATH = "$PWD/target/audit/node_modules"
$env:CHROME = 'C:\Program Files\Google\Chrome\Application\chrome.exe'
node src/test/browser/audit.cjs create
```

3. Stop the application. In the disposable database only, run `UPDATE accounts SET admin=TRUE WHERE handle='river' AND id=1;`. Restart the application with the same database. To repeat the database restart check, also restart the dedicated test MySQL instance before the application.
4. Run the two remaining phases in order. Each phase expects the state left by the previous one.

```powershell
node src/test/browser/audit.cjs restart
node src/test/browser/audit.cjs controls
```

The tests use known fixture credentials. Stop the test application and retire the disposable database after the run.

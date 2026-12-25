# ConnectSphere

ConnectSphere is a Spring Boot social network with a Thymeleaf application shell, responsive HTML, CSS and JavaScript, Spring Security sessions, REST and STOMP. See the [architecture](ARCHITECTURE.md) and [Flyway migrations](src/main/resources/db/migration/).

## Run locally

Install a JDK 17, MySQL Server 8 and its command-line client. Start MySQL and set JAVA_HOME to the JDK directory. Run commands from the directory containing pom.xml. The wrapper downloads Maven 3.9.12 and dependencies on the first build. No system Maven or Node installation is required to run the app.

Check the tools in PowerShell and enter the MySQL prompt. Substitute your administrator account if different.

```powershell
& "$env:JAVA_HOME\bin\java.exe" -version
.\mvnw.cmd -v
mysql.exe -h localhost -P 3306 -u root -p
```

For a **new installation**, run these statements at the MySQL prompt. Replace the password with a unique value. For an existing installation, reuse its database and credentials. Back up the database before applying new migrations.

```sql
CREATE DATABASE connectsphere CHARACTER SET utf8mb4;
CREATE USER 'connectsphere'@'localhost' IDENTIFIED BY 'replace-with-local-secret';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
  ON connectsphere.* TO 'connectsphere'@'localhost';
EXIT;
```

Back in PowerShell, use a fresh shell without SPRING_DATASOURCE_* or TEST_DB_* overrides. Enter the application database password when prompted.

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/connectsphere'
$env:DB_USER = 'connectsphere'
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Database password' -AsSecureString)).Password
.\mvnw.cmd package
if ($LASTEXITCODE -ne 0) { throw 'Maven build failed' }
& "$env:JAVA_HOME\bin\java.exe" -jar target/connectsphere-0.1.0.jar --server.address=127.0.0.1
```

Wait for `Started Sphere`. Open [the local application](http://127.0.0.1:8080/) or run `Invoke-RestMethod http://127.0.0.1:8080/api/csrf` in a second shell and check for a token and header. Stop with Ctrl+C. If port 8080 is occupied, append `--server.port=8081` and change the browser and API URLs accordingly. On a new terminal session, set the three database variables again. If MySQL denies access, check the credentials with `mysql.exe -h localhost -P 3306 -u connectsphere -p connectsphere`.

On Unix use `sh mvnw package`, export DB_PASSWORD in the shell and run the same jar. DB_USER defaults to connectsphere and DB_URL to jdbc:mysql://localhost:3306/connectsphere. Flyway applies versioned SQL on startup, then Hibernate validates mappings. Use new migrations for future schema changes. For HTTPS deployments set COOKIE_SECURE=true. Keep secrets outside source control.

## Browser walkthrough

Open [ConnectSphere](http://127.0.0.1:8080/) and select Create an account. Registration signs you in. Use separate browser profiles to try private messages and real-time notifications with two accounts. No seed accounts or social activity are included.

- Home shows recent posts. Following narrows the timeline to your own posts, followed accounts and joined communities. Use the photo control to attach a PNG or JPEG up to 6 MB, 20 megapixels and 10,000 pixels per side. The server re-encodes images to JPEG and stores them in MySQL.
- Explore shows the 12 most engaged posts among the latest 200 visible posts, ranked by total reactions, comments and shares. Trending hashtags count distinct posts in that same pool. Suggestions exclude yourself and people you already follow. Communities rank by member count.
- Use the top search field to find posts, people or communities. Click a hashtag to search for it. Open a profile to follow or send a message. Edit profile leads to photo, bio, theme and privacy settings.
- Use Communities to create or join a group and post to it. Open Bookmarks for private saves. Notifications supports activity filters and bulk read status. Admin users see a dashboard with site counts, a seven-day UTC activity chart and moderation actions.
- On mobile, open the navigation from the upper left. In Explore, swipe the recommendation cards horizontally. On narrow screens the theme switch is available in Settings.

The application serves Inter, Bootstrap Icons and the STOMP client locally from `src/main/resources/static/assets` with their licenses. No Node build or external CDN is needed at runtime.

## Try the API

Use a persistent cookie jar. All writes including login, logout and registration need the current CSRF header. This PowerShell example uses a fresh account. Skip registration on subsequent runs.

```powershell
$api = 'http://127.0.0.1:8080/api'
$csrf = Invoke-RestMethod "$api/csrf" -SessionVariable session
$headers = @{'X-CSRF-TOKEN' = $csrf.token}
$password = [System.Net.NetworkCredential]::new('', (Read-Host 'New password' -AsSecureString)).Password
$account = @{handle='river';displayName='River';email='river@example.org';password=$password}
Invoke-RestMethod "$api/register" -Method Post -WebSession $session -Headers $headers -ContentType application/json -Body ($account | ConvertTo-Json)
Invoke-RestMethod "$api/login" -Method Post -WebSession $session -Headers $headers -Body @{username='river';password=$password}
$headers['X-CSRF-TOKEN'] = (Invoke-RestMethod "$api/csrf" -WebSession $session).token
Invoke-RestMethod "$api/posts" -Method Post -WebSession $session -Headers $headers -ContentType application/json -Body '{"body":"Hello, ConnectSphere!"}'
Invoke-RestMethod "$api/posts?scope=feed" -WebSession $session
Invoke-RestMethod "$api/logout" -Method Post -WebSession $session -Headers $headers
```

Handles accept 3–32 letters, digits or underscores (ASCII). Passwords require 10 or more characters and at most 72 UTF-8 bytes. Login uses form encoding. Other request bodies use JSON. Refresh CSRF after authentication changes. Errors include 400 for invalid input, 401 for missing authentication or failed login, 403 for denied access or invalid CSRF, 404 for unavailable resources and 409 for conflicting records.

## REST reference

Prefix routes with `/api`. IDs are numeric. Lists accept zero-based `page` and return up to 20 results, newest first except comments. PUT adds a relationship and DELETE removes it.

| Method and route | Input or result |
| --- | --- |
| GET /csrf | Token and header name |
| POST /register | handle, displayName, email, password |
| POST /login, POST /logout | username and password for login, empty for logout |
| GET /me | Profile, preferences, email, admin flag and unread notice count |
| PUT /me | displayName, bio, dark, hideStatus, followersOnly, all required |
| GET /users?q=, GET /users/{id} | Search by name or handle, view profile |
| GET /users/{id}/followers or /following | Social graph |
| PUT or DELETE /users/{id}/follow | Follow or unfollow |
| GET /communities?q=, POST /communities | Search or create with name and description |
| PUT or DELETE /communities/{id}/membership | Join or leave. Owner remains a member |
| GET /posts | scope=all for discovery, feed for own, followed and joined content, saved for private bookmarks. Optional q, author and circle filters |
| POST /posts | body up to 3000 characters, optional circleId and originalId. Shares allow an empty string |
| GET or DELETE /posts/{id} | View or hide an owned post |
| PUT or DELETE /posts/{id}/like or /bookmark | Like or save |
| GET or POST /posts/{id}/comments | Read or send body up to 1000 characters with optional parentId |
| GET /messages?peer= | Omit peer to retrieve all personal messages |
| POST /messages | recipientId and body up to 2000 characters |
| GET /notifications, PUT /notifications/{id}/seen | Personal inbox and read state |
| GET /admin/stats, DELETE /admin/posts/{id} | Counts including hidden records, and moderation |
| GET /admin/week | Post totals by UTC day |
| GET /discover, GET /trending | Suggested users, communities and hashtags, and ranked posts |
| GET /users/{id}/activity | Post, like and comment totals plus recent photos |
| GET /communities/{id} | Community details and membership |
| POST /me/avatar, POST /posts/photo | Multipart file field named file. Posts also take body and optional circleId |
| GET /photos/{id} | Authenticated JPEG for visible content |
| PUT /notifications/seen | Mark all personal notifications read |
| GET /notifications/unread | Number of unread notifications for this account |
| PUT /me/theme?dark=true | Change only the theme. Use false for light mode |

All signups are ordinary members. To provision an administrator, verify the account with `SELECT id, handle FROM connectsphere.accounts;` and run `UPDATE connectsphere.accounts SET admin = TRUE WHERE id = 42;` with the intended ID, then log in again. Admin APIs check both the session role and current database flag. Setting the flag to FALSE revokes API access even for existing sessions.

GET /posts, /communities and /users return X-Has-More for pagination. See the [final audit](AUDIT.md) for the test matrix and browser test instructions.

## Live events

Open a same-origin native WebSocket at `/ws` using the authenticated session. Connect with STOMP 1.2 and subscribe to `/user/queue/events`. SEND JSON to `/app/chat` with the same fields as POST /messages or to `/app/typing` with recipientId and typing (boolean). The server derives the sender from the session. Events contain type (message, notification, read, typing or error) and data. The read event signals a change in notification read status across sessions. Both chat participants receive the message. Deduplicate by ID if also using REST. Reload history after reconnecting. Typing is transient and clients should clear it on timeout.

Presence reflects active connections when profiles are fetched. Hidden status returns null and suppresses typing. followersOnly restricts new inbound chats and typing to followers. Communities and posts remain readable by every authenticated account. Bookmarks, chats and notices are scoped to the signed-in member.

## Tests and deployment boundaries

Run `.\mvnw.cmd test` on Windows or `sh mvnw test` on Unix. The default suite uses H2 in MySQL mode and a random HTTP port. It exercises security, timelines, sharing, moderation, membership, private history, live delivery and logout.

For MySQL integration tests, create a **new disposable schema** such as `connectsphere_test` with the grants shown above, scoped to that schema and a dedicated test user. The tests persist fixtures and require unused handles. Never use the application database for this step. In PowerShell run

```powershell
$env:TEST_DB_URL = 'jdbc:mysql://localhost:3306/connectsphere_test'
$env:TEST_DB_USER = 'connectsphere_test'
$env:TEST_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Test DB password' -AsSecureString)).Password
try { .\mvnw.cmd test } finally {
  Remove-Item Env:TEST_DB_URL, Env:TEST_DB_USER, Env:TEST_DB_PASSWORD
}
```

Login and registration each allow 30 POSTs per remote address per calendar minute on one instance. A 429 response includes Retry-After in seconds. The limiter uses the address seen by the servlet container. With a reverse proxy, configure trusted client address handling and edge throttling so clients do not share a single budget.

The in-memory STOMP broker, presence and servlet sessions target one server. Messages and notices are durable, live delivery is best effort. Before public deployment configure TLS, backups and monitoring. Review dependency updates, load-test feeds and move presence and messaging to shared infrastructure before horizontal scaling.

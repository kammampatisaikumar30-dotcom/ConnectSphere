# ConnectSphere architecture

Use one Spring Boot application and one MySQL schema. Same-origin clients authenticate with a session cookie and submit CSRF tokens. Controllers validate JSON and derive identity from SecurityContext. Transactional services enforce ownership and visibility, Spring Data repositories and Hibernate persist changes. Publish private STOMP events after commit. Single-node presence tracks multiple sessions. Persist messages and notices for offline retrieval.

## Schema
- accounts has unique normalized handle and email, password hash, display name, bio, theme, message and presence preferences and role.
- circles has a unique name and owner. Membership and following are unique directed pairs.
- posts belong to authors and optionally a circle. A share points to the original post. Comments reference a post, author and optional parent in the same thread.
- Likes and bookmarks are unique member/post pairs. Bookmarks are private.
- Messages reference sender and recipient. Notices reference recipient and actor and optionally a post. Index timeline, inbox and conversation lookups.
- Public content is readable by authenticated members. Moderation hides posts including reposts. Keep foreign keys intact.
- Photos store re-encoded JPEG bytes separately from posts and accounts. Authenticated requests check that an image is still referenced by a current avatar or visible post before returning it.

## Browser application

Spring MVC serves the Thymeleaf template at the root. It renders either authentication or the signed-in navigation shell. The JavaScript module resolves hash routes, fills the current view from authenticated REST endpoints and subscribes to the personal STOMP queue. It escapes member content before inserting HTML. CSS variables define both themes. The account preference persists in MySQL and local storage keeps the theme during login.

Home uses a fixed navigation rail, a central timeline and a discovery column. Tablet layouts collapse the rail. Phones stack the timeline and recommendations, split conversations into separate list and thread views, and provide a horizontally scrollable Explore strip. The six screenshot references informed authentication, feed, profile, chat, notifications and admin. Explore uses the same components and ranking data as Home.

Discovery uses read-only SQL queries for aggregate ranking and retrieves the matching domain objects through the same repositories as the feed. The admin chart aggregates posts across seven UTC days. Profile engagement excludes hidden posts and shares of hidden originals.

## Delivery order and folders
1. Root pom and wrapper, src/main/resources for configuration and Flyway migrations.
2. src/main/java/social/sphere for entities, repositories, security and transactional services. Implement accounts, social graph, timeline, discovery, moderation, then private chat and events.
3. src/test/java/social/sphere for integration tests with isolated H2 in MySQL mode. Verify migrations separately on MySQL.
4. src/main/resources/templates for the Thymeleaf shell and src/main/resources/static/assets for styles, scripts, icons, font and dependency licenses.
5. Document setup, API contract and operational limits in README.

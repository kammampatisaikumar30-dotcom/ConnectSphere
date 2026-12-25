package social.sphere;

import static social.sphere.Errors.*;
import static social.sphere.Network.page;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@Transactional
class Api {
  private final Network n;
  private final BCryptPasswordEncoder passwords;

  Api(Network n, BCryptPasswordEncoder passwords) {
    this.n = n;
    this.passwords = passwords;
  }

  @GetMapping("/csrf")
  Object csrf(CsrfToken token) {
    return Map.of("token", token.getToken(), "header", token.getHeaderName());
  }

  record Signup(
      @NotNull @Pattern(regexp = "[a-zA-Z0-9_]{3,32}") String handle,
      @Email @NotBlank @Size(max = 254) String email,
      @NotBlank @Size(max = 60) String displayName,
      @NotBlank @Size(min = 10, max = 72) String password) {}

  @PostMapping("/register")
  Object register(@Valid @RequestBody Signup form) {
    check(form.password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72);
    Account a = new Account();
    a.handle = form.handle.toLowerCase(Locale.ROOT);
    a.email = form.email.toLowerCase(Locale.ROOT);
    a.displayName = form.displayName.strip();
    a.bio = "";
    a.passwordHash = passwords.encode(form.password);
    return n.person(n.accounts.save(a));
  }

  @GetMapping("/me")
  Object me() {
    Account a = n.me();
    return Map.of(
        "profile",
        n.profile(a, a),
        "email",
        a.email,
        "dark",
        a.dark,
        "hideStatus",
        a.hideStatus,
        "followersOnly",
        a.followersOnly,
        "admin",
        a.admin,
        "unread",
        n.notices.countByRecipientAndSeenFalse(a));
  }

  record Settings(
      @NotBlank @Size(max = 60) String displayName,
      @NotNull @Size(max = 500) String bio,
      @NotNull Boolean dark,
      @NotNull Boolean hideStatus,
      @NotNull Boolean followersOnly) {}

  @PutMapping("/me")
  Object edit(@Valid @RequestBody Settings form) {
    Account a = n.me();
    a.displayName = form.displayName.strip();
    a.bio = form.bio.strip();
    a.dark = form.dark;
    a.hideStatus = form.hideStatus;
    a.followersOnly = form.followersOnly;
    return me();
  }

  private Object results(org.springframework.data.domain.Slice<?> slice) {
    return org.springframework.http.ResponseEntity.ok()
        .header("X-Has-More", Boolean.toString(slice.hasNext()))
        .body(slice.getContent());
  }

  @GetMapping("/users")
  Object users(
      @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page) {
    return results(n
        .accounts
        .findByHandleContainingOrDisplayNameContainingIgnoreCase(
            q.toLowerCase(Locale.ROOT), q, page(page))
        .map(n::person));
  }

  @PutMapping("/me/theme")
  void theme(@RequestParam boolean dark) {
    n.me().dark = dark;
  }

  @GetMapping("/notifications/unread")
  long unread() {
    return n.notices.countByRecipientAndSeenFalse(n.me());
  }

  @GetMapping("/users/{id}")
  Object profile(@PathVariable long id) {
    return n.profile(n.me(), n.account(id));
  }

  @GetMapping("/users/{id}/followers")
  Object followers(@PathVariable long id, @RequestParam(defaultValue = "0") int page) {
    return n.follows.findByTarget(n.account(id), page(page)).stream()
        .map(f -> n.person(f.member))
        .toList();
  }

  @GetMapping("/users/{id}/following")
  Object following(@PathVariable long id, @RequestParam(defaultValue = "0") int page) {
    return n.follows.findByMember(n.account(id), page(page)).stream()
        .map(f -> n.person(f.target))
        .toList();
  }

  @PutMapping("/users/{id}/follow")
  void follow(@PathVariable long id) {
    n.follow(n.me(), n.account(id), true);
  }

  @DeleteMapping("/users/{id}/follow")
  void unfollow(@PathVariable long id) {
    n.follow(n.me(), n.account(id), false);
  }

  @PutMapping("/communities/{id}/membership")
  void join(@PathVariable long id) {
    n.join(n.me(), n.circle(id), true);
  }

  @DeleteMapping("/communities/{id}/membership")
  void unjoin(@PathVariable long id) {
    n.join(n.me(), n.circle(id), false);
  }

  @PutMapping("/posts/{id}/like")
  void react(@PathVariable long id) {
    n.react(n.me(), n.post(id), true);
  }

  @DeleteMapping("/posts/{id}/like")
  void unreact(@PathVariable long id) {
    n.react(n.me(), n.post(id), false);
  }

  @PutMapping("/posts/{id}/bookmark")
  void save(@PathVariable long id) {
    n.save(n.me(), n.post(id), true);
  }

  @DeleteMapping("/posts/{id}/bookmark")
  void unsave(@PathVariable long id) {
    n.save(n.me(), n.post(id), false);
  }

  record Group(
      @NotBlank @Size(max = 80) String name, @NotNull @Size(max = 500) String description) {}

  @PostMapping("/communities")
  Object create(@Valid @RequestBody Group form) {
    Circle c = new Circle();
    c.owner = n.me();
    c.name = form.name.strip();
    c.description = form.description.strip();
    n.circles.save(c);
    n.join(c.owner, c, true);
    return n.group(c.owner, c);
  }

  @GetMapping("/communities")
  Object groups(
      @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page) {
    Account a = n.me();
    return results(n.circles.findByNameContainingIgnoreCase(q, page(page))
        .map(c -> n.group(a, c)));
  }

  record Draft(@NotNull @Size(max = 3000) String body, Long circleId, Long originalId) {}

  @PostMapping("/posts")
  Object post(@Valid @RequestBody Draft d) {
    return n.publish(n.me(), d.body, d.circleId, d.originalId);
  }

  @GetMapping("/posts/{id}")
  Object get(@PathVariable long id) {
    return n.entry(n.me(), n.post(id));
  }

  @DeleteMapping("/posts/{id}")
  void remove(@PathVariable long id) {
    Post p = n.post(id);
    require(p.author.id.equals(n.me().id));
    p.hidden = true;
  }

  @GetMapping("/posts")
  Object list(
      @RequestParam(defaultValue = "all") String scope,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(required = false) Long author,
      @RequestParam(required = false) Long circle,
      @RequestParam(defaultValue = "0") int page) {
    check(Set.of("all", "feed", "saved").contains(scope));
    Account a = n.me();
    String term = q.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    return results(n.posts.timeline(a, scope, term, author, circle, page(page))
        .map(p -> n.entry(a, p)));
  }

  record Reply(@NotBlank @Size(max = 1000) String body, Long parentId) {}

  @PostMapping("/posts/{id}/comments")
  Object reply(@PathVariable long id, @Valid @RequestBody Reply form) {
    return n.reply(n.me(), n.post(id), form.body, form.parentId);
  }

  @GetMapping("/posts/{id}/comments")
  Object thread(@PathVariable long id, @RequestParam(defaultValue = "0") int page) {
    page(page);
    return n
        .remarks
        .findByPostOrderByIdAsc(
            n.post(id), org.springframework.data.domain.PageRequest.of(page, 20))
        .stream()
        .map(n::comment)
        .toList();
  }

  @GetMapping("/notifications")
  Object notices(@RequestParam(defaultValue = "0") int page) {
    return n.notices.findByRecipientOrderByIdDesc(n.me(), page(page)).stream()
        .map(n::alert)
        .toList();
  }

  @PutMapping("/notifications/seen")
  void readAll() {
    Account recipient = n.me();
    n.notices.readAll(recipient);
    n.syncReadState(recipient);
  }

  @GetMapping("/communities/{id}")
  Object group(@PathVariable long id) {
    return n.group(n.me(), n.circle(id));
  }

  @PutMapping("/notifications/{id}/seen")
  void seen(@PathVariable long id) {
    Notice notice = n.notices.findById(id).orElseThrow(Errors::missing);
    require(notice.recipient.id.equals(n.me().id));
    notice.seen = true;
    n.syncReadState(notice.recipient);
  }

  @GetMapping("/admin/stats")
  Object stats() {
    return Map.of(
        "users",
        n.accounts.count(),
        "posts",
        n.posts.count(),
        "communities",
        n.circles.count(),
        "comments",
        n.remarks.count());
  }

  @DeleteMapping("/admin/posts/{id}")
  void moderate(@PathVariable long id) {
    n.post(id).hidden = true;
  }
}

package social.sphere;

import static social.sphere.Errors.*;

import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
class Network {
  final Accounts accounts;
  final Follows follows;
  final Memberships memberships;
  final Circles circles;
  final Posts posts;
  final Remarks remarks;
  final Bookmarks bookmarks;
  final Reactions reactions;
  final Notices notices;
  final Chats chats;
  final ApplicationEventPublisher events;
  final Presence presence;

  Network(
      Accounts accounts,
      Follows follows,
      Memberships memberships,
      Circles circles,
      Posts posts,
      Remarks remarks,
      Bookmarks bookmarks,
      Reactions reactions,
      Notices notices,
      Chats chats,
      ApplicationEventPublisher events,
      Presence presence) {
    this.accounts = accounts;
    this.follows = follows;
    this.memberships = memberships;
    this.circles = circles;
    this.posts = posts;
    this.remarks = remarks;
    this.bookmarks = bookmarks;
    this.reactions = reactions;
    this.notices = notices;
    this.chats = chats;
    this.events = events;
    this.presence = presence;
  }

  static Pageable page(int number) {
    check(number >= 0 && number < 1000000);
    return PageRequest.of(number, 20, Sort.by("id").descending());
  }

  Account me() {
    return accounts
        .findByHandle(SecurityContextHolder.getContext().getAuthentication().getName())
        .orElseThrow(Errors::missing);
  }

  Account account(long id) {
    return accounts.findById(id).orElseThrow(Errors::missing);
  }

  Circle circle(long id) {
    return circles.findById(id).orElseThrow(Errors::missing);
  }

  Post post(long id) {
    Post p = posts.findById(id).orElseThrow(Errors::missing);
    if (p.hidden || (p.original != null && p.original.hidden)) throw missing();
    return p;
  }

  record Person(long id, String handle, String displayName, Boolean online, Long avatar) {}

  Person person(Account a) {
    return new Person(
        a.id, a.handle, a.displayName, a.hideStatus ? null : presence.online(a.handle), a.avatar);
  }

  Object profile(Account viewer, Account a) {
    return Map.of(
        "user",
        person(a),
        "bio",
        a.bio,
        "following",
        follows.countByMember(a),
        "followers",
        follows.countByTarget(a),
        "followed",
        follows.existsByMemberAndTarget(viewer, a));
  }

  Object group(Account viewer, Circle c) {
    return Map.of(
        "id",
        c.id,
        "name",
        c.name,
        "description",
        c.description,
        "owner",
        person(c.owner),
        "members",
        memberships.countByCircle(c),
        "joined",
        memberships.existsByMemberAndCircle(viewer, c));
  }

  record Content(
      long id,
      Person author,
      String body,
      java.time.Instant createdAt,
      Long circleId,
      String circleName, Long photo) {}

  Content content(Post p) {
    return new Content(
        p.id,
        person(p.author),
        p.body,
        p.createdAt,
        p.circle == null ? null : p.circle.id,
        p.circle == null ? null : p.circle.name, p.photo);
  }

  record Entry(
      Content post, Content original, long likes, long comments, boolean liked, boolean saved) {}

  Entry entry(Account viewer, Post p) {
    return new Entry(
        content(p),
        p.original == null ? null : content(p.original),
        reactions.countByPost(p),
        remarks.countByPost(p),
        reactions.existsByMemberAndPost(viewer, p),
        bookmarks.existsByMemberAndPost(viewer, p));
  }

  record Alert(
      long id, Person actor, String kind, Long postId, boolean seen, java.time.Instant createdAt) {}

  Alert alert(Notice n) {
    Post p = n.post;
    boolean available = p != null && !p.hidden && (p.original == null || !p.original.hidden);
    return new Alert(
        n.id, person(n.actor), n.kind, available ? p.id : null, n.seen, n.createdAt);
  }

  void syncReadState(Account recipient) {
    events.publishEvent(new Delivery(recipient.handle, "read", notices.countByRecipientAndSeenFalse(recipient)));
  }

  void notify(Account actor, Account recipient, String kind, Post post) {
    if (actor.id.equals(recipient.id)) return;
    Notice n = new Notice();
    n.actor = actor;
    n.recipient = recipient;
    n.kind = kind;
    n.post = post;
    notices.save(n);
    events.publishEvent(new Delivery(recipient.handle, "notification", alert(n)));
  }

  void follow(Account a, Account b, boolean enabled) {
    check(!a.id.equals(b.id));
    if (!enabled) follows.deleteByMemberAndTarget(a, b);
    else if (!follows.existsByMemberAndTarget(a, b)) {
      Follow link = new Follow();
      link.member = a;
      link.target = b;
      follows.save(link);
      notify(a, b, "follow", null);
    }
  }

  void join(Account a, Circle b, boolean enabled) {
    if (!enabled) require(!b.owner.id.equals(a.id));
    if (!enabled) memberships.deleteByMemberAndCircle(a, b);
    else if (!memberships.existsByMemberAndCircle(a, b)) {
      Membership link = new Membership();
      link.member = a;
      link.circle = b;
      memberships.save(link);
    }
  }

  void react(Account a, Post b, boolean enabled) {

    if (!enabled) reactions.deleteByMemberAndPost(a, b);
    else if (!reactions.existsByMemberAndPost(a, b)) {
      Reaction link = new Reaction();
      link.member = a;
      link.post = b;
      reactions.save(link);
      notify(a, b.author, "like", b);
    }
  }

  void save(Account a, Post b, boolean enabled) {

    if (!enabled) bookmarks.deleteByMemberAndPost(a, b);
    else if (!bookmarks.existsByMemberAndPost(a, b)) {
      Bookmark link = new Bookmark();
      link.member = a;
      link.post = b;
      bookmarks.save(link);
    }
  }

  Entry publish(Account a, String body, Long circleId, Long originalId) {
    return publish(a, body, circleId, originalId, null);
  }

  Entry publish(Account a, String body, Long circleId, Long originalId, Long photo) {
    check(!body.isBlank() || originalId != null || photo != null);
    Post p = new Post();
    p.photo = photo;
    p.author = a;
    p.body = body.strip();
    if (circleId != null) {
      p.circle = circle(circleId);
      require(memberships.existsByMemberAndCircle(a, p.circle));
    }
    if (originalId != null) {
      Post source = post(originalId);
      p.original = source.original == null ? source : source.original;
    }
    posts.save(p);
    if (p.original != null) notify(a, p.original.author, "share", p);
    return entry(a, p);
  }

  record Comment(long id, Person author, String body, Long parentId, java.time.Instant createdAt) {}

  Comment comment(Remark r) {
    return new Comment(
        r.id, person(r.author), r.body, r.parent == null ? null : r.parent.id, r.createdAt);
  }

  Comment reply(Account a, Post p, String body, Long parent) {
    Remark r = new Remark();
    r.author = a;
    r.post = p;
    r.body = body.strip();
    if (parent != null) {
      r.parent = remarks.findById(parent).orElseThrow(Errors::missing);
      check(r.parent.post.id.equals(p.id));
    }
    remarks.save(r);
    notify(a, parent == null ? p.author : r.parent.author, parent == null ? "comment" : "reply", p);
    return comment(r);
  }
}

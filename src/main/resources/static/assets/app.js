const $ = (selector, root = document) => root.querySelector(selector);
const view = $("#view"),
  modal = $("#modal"),
  auth = $("#auth");
const esc = (value) =>
  String(value ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#39;");
const icon = (name) =>
  `<svg aria-hidden="true"><use href="/assets/icons.svg#${name}"/></svg>`;
const btn = (action, image, label, cls = "", text = "") =>
  `<button type="button" class="${cls}" data-action="${action}" aria-label="${label}" title="${label}">${icon(image)}${text}</button>`;
const link = (path, image, title) =>
  `<a href="#${path}" title="${title}" aria-label="${title}" class="hover">${icon(image)}</a>`;
const empty = (image, title, copy, extra = "") =>
  `<div class="card empty"><span class="tile">${icon(image)}</span><h2>${title}</h2>${copy}<br>${extra}</div>`;
const tabs = (items, active) =>
  `<div class="tabs">${items.map(([path, title]) => `<a class="${path === active ? "selected" : ""}" href="#${path}">${title}</a>`).join("")}</div>`;
const panel = (title, content, more = "") =>
  `<section class="stack card"><div class="between"><h2>${title}</h2>${more}</div>${content}</section>`;
let me,
  user,
  csrf,
  client,
  route,
  arg,
  filter,
  page,
  version = 0,
  timeout,
  typingTimer;
const theme = (dark) => {
  document.documentElement.classList.toggle("dark", dark);
  localStorage.setItem("cs-dark", dark);
};
theme(localStorage.getItem("cs-dark") === "true");
function toast(message) {
  const node = $("#toast");
  (modal.open ? modal : document.body).append(node);
  node.textContent = message;
  clearTimeout(timeout);
  timeout = setTimeout(() => (node.textContent = ""), 3800);
}
function popup(title, html) {
  document.body.append($("#toast"));
  modal.innerHTML = `<div class="between"><h2>${title}</h2>${btn("close", "x-lg", "Close")}</div><br>${html}`;
  modal.showModal();
}
async function api(path, method = "GET", data) {
  const headers = {},
    options = { method, headers };
  if (method !== "GET") {
    headers[csrf.header] = csrf.token;
    if (data instanceof FormData || data instanceof URLSearchParams)
      options.body = data;
    else if (data) {
      headers["Content-Type"] = "application/json";
      options.body = JSON.stringify(data);
    }
  }
  const r = await fetch("/api/" + path, options);
  if (r.status === 401 && !auth) {
    location.reload();
    throw Error("Please sign in again.");
  }
  const raw = await r.text();
  let body;
  try {
    body = JSON.parse(raw);
  } catch {}
  if (r.status === 429) throw Error("Please wait a minute before trying again.");
  if (!r.ok)
    throw Error(
      path === "login"
        ? "Check your handle and password."
        : r.status === 409
          ? "That handle, email or name is already in use."
          : r.status === 413
            ? "Choose a photo under 6 MB."
            : r.status === 403
              ? "This action is restricted."
              : body?.field
                ? body.field + " " + body.error
                : body?.error || "Could not complete the request.",
    );
  if (Array.isArray(body) && r.headers.has("X-Has-More"))
    body.hasMore = r.headers.get("X-Has-More") === "true";
  return body;
}
const send = (path, data) => api(path, "POST", data);
const date = (t) =>
  new Date(t).toLocaleDateString(undefined, { month: "short", day: "numeric" });
const clock = (t) =>
  new Date(t).toLocaleTimeString(undefined, {
    hour: "numeric",
    minute: "2-digit",
  });
function ago(t) {
  const mins = Math.floor((Date.now() - Date.parse(t)) / 60000);
  return mins < 1
    ? "Just now"
    : mins < 60
      ? mins + "m ago"
      : mins < 1440
        ? Math.floor(mins / 60) + "h ago"
        : date(t);
}
function avatar(u) {
  const letters = u.displayName
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((x) => Array.from(x)[0])
    .join("");
  return `<span class="avatar ${u.online ? "online" : ""}" style="--h:${(u.id * 71 + 175) % 360}">${u.avatar ? `<img src="/api/photos/${u.avatar}" alt="">` : esc(letters.toUpperCase())}</span>`;
}
const person = (u, sub = "", dest = "profile/" + u.id) =>
  `<a class="person grow" href="#${dest}">${avatar(u)}<div class="grow"><b class="name ellipsis">${esc(u.displayName)}</b><small class="ellipsis">${sub || "@" + esc(u.handle)}</small></div></a>`;
const people = (list) =>
  list
    .map(
      (u) =>
        `<div class="row">${person(u)}${u.id !== user.id ? link("messages/" + u.id, "chat-dots", "Message") : ""}</div>`,
    )
    .join("");
const group = (c) =>
  `<a href="#community/${c.id}" class="row"><span class="groupicon">${icon("people")}</span><div class="grow"><b>${esc(c.name)}</b><br><small>${c.members} member${c.members === 1 ? "" : "s"}</small></div></a>`;
const navs = [
  ["home", "house-door", "Home"],
  ["explore", "compass", "Explore"],
  ["messages", "chat-dots", "Messages"],
  ["notifications", "bell", "Notifications"],
  ["profile", "person-circle", "My profile"],
  ["communities", "people", "Communities"],
  ["saved", "bookmark", "Bookmarks"],
  ["settings", "gear", "Settings"],
];
function shell() {
  const items = me.admin
    ? [...navs, ["admin", "grid", "Admin dashboard"]]
    : navs;
  $("nav").innerHTML =
    items
      .map(
        ([path, i, label], index) =>
          `${index === 0 ? "<small>Main menu</small>" : index === 5 ? "<small>Library</small>" : ""}<a href="#${path}" class="navlink ${route === path ? "current" : ""}">${icon(i)}${label}</a>`,
      )
      .join("") +
    btn("create", "plus-lg", "Create post", "primary", "Create post");
  $("#account").innerHTML =
    `<div class="row">${person(user)}${btn("logout", "box-arrow-right", "Log out")}</div>`;
  $("#tools").innerHTML =
    btn("theme", me.dark ? "sun" : "moon-stars", "Switch theme") +
    link("messages", "chat-dots", "Messages") +
    `<a class="hover" href="#notifications" aria-label="Notifications">${icon("bell")}${me.unread ? `<span class="badge">${me.unread}</span>` : ""}</a><a href="#profile" aria-label="My profile">${avatar(user)}</a>`;
  $("#search input").value = route === "explore" ? arg : "";
}
const upload = (label) =>
  `<label class="upload">${icon("image")}${label}<input hidden type="file" accept="image/png,image/jpeg" name="file"></label>`;
function composer(circle = "", original = "") {
  return `<form class="composer card" data-form="post" data-circle="${circle}" data-original="${original}">
 <div class="row">${avatar(user)}<textarea name="body" aria-label="Post text" maxlength="3000" rows="1" placeholder="${original ? "Add your thoughts…" : "What’s on your mind, " + esc(user.displayName.split(" ")[0]) + "?"}"></textarea></div>
 <div class="preview"></div><div class="actions">${original ? "<small>Repost to your profile</small>" : upload("Photo")}<button class="primary">${icon("send")}${original ? "Share" : "Post"}</button></div></form>`;
}
function content(p) {
  return `<div class="between">${person(p.author, `@${esc(p.author.handle)} · ${ago(p.createdAt)}`)}${p.circleId ? `<a class="link" href="#community/${p.circleId}">${esc(p.circleName)}</a>` : ""}</div>
 ${p.body ? `<div class="body">${rich(p.body)}</div>` : ""}${p.photo ? `<a href="/api/photos/${p.photo}" target="_blank" rel="noopener"><img class="media" src="/api/photos/${p.photo}" alt="Photo by ${esc(p.author.displayName)}"></a>` : ""}`;
}
function postCard({ post: p, original, likes, liked, comments, saved }) {
  return `<article class="card post" data-id="${p.id}">${content(p)}${original ? `<section class="quote">${content(original)}<a class="link" href="#post/${original.id}">Original post</a></section>` : ""}
 <div class="actions">${btn("like", liked ? "heart-fill" : "heart", liked ? "Unlike" : "Like", liked ? "liked" : "", likes + " <span>" + (likes === 1 ? "Like" : "Likes") + "</span>")}
 ${btn("comments", "chat", "Comments", "", comments + " <span>" + (comments === 1 ? "Comment" : "Comments") + "</span>")}${btn("share", "repeat", "Share", "", "<span>Share</span>")}
 ${btn("bookmark", saved ? "bookmark-fill" : "bookmark", saved ? "Remove bookmark" : "Bookmark", saved ? "active" : "")}
 ${p.author.id === user.id || me.admin ? btn("delete", "trash", "Delete post") : ""}</div>
 <section class="thread"></section></article>`;
}
function pager(list, more = list.hasMore ?? list.length === 20) {
  return `<div class="between">${page ? btn("prev", "arrow-left", "Previous", "outline", "Previous") : ""}${more ? btn("next", "arrow-right", "Next", "outline", "Next") : ""}</div>`;
}
const posts = (list) =>
  list.length
    ? list.map(postCard).join("") + pager(list)
    : empty(
        "layers",
        "No posts here yet",
        "Share an update or find new people to follow.",
        '<a class="link" href="#explore">Explore ConnectSphere</a>',
      );
async function home() {
  const [entries, side] = await Promise.all([
    api(
      "posts?scope=" + (arg === "following" ? "feed" : "all") + "&page=" + page,
    ),
    sidebar(),
  ]);
  return `<div class="dashboard"><div class="stack"><div class="between wrap"><h1>Home</h1>${tabs(
    [
      ["home", "For you"],
      ["home/following", "Following"],
    ],
    arg ? "home/following" : "home",
  )}</div>${composer()}${posts(entries)}</div>${side}</div>`;
}
async function thread(article) {
  const target = $(".thread", article),
    id = article.dataset.id;
  const comments = await collect("posts/" + id + "/comments");
  target.innerHTML = `<div class="stack comments">${comments
    .map(
      (
        c,
      ) => `<div class="row">${avatar(c.author)}<div class="grow"><a class="name" href="#profile/${c.author.id}">${esc(c.author.displayName)}</a> <time>${ago(c.createdAt)}</time>
 ${c.parentId ? `<div class="muted">↳ Reply to @${esc(comments.find((p) => p.id === c.parentId)?.author.handle)}</div>` : ""}<div>${esc(c.body)}</div>
 <button class="link" data-action="reply" data-parent="${c.id}" data-handle="${esc(c.author.handle)}">Reply</button></div></div>`,
    )
    .join("")}
 <form data-form="comment"><div class="reply"></div><div class="row"><input aria-label="Comment" name="body" maxlength="1000" placeholder="Write a comment…" required><button class="primary" aria-label="Send comment">${icon("send")}</button></div></form></div>`;
}
async function collect(path) {
  const all = [];
  for (let i = 0; ; i++) {
    const batch = await api(
      path + (path.includes("?") ? "&" : "?") + "page=" + i,
    );
    all.push(...batch);
    if (batch.length < 20) return all;
  }
}

function access() {
  const signup = location.hash === "#signup";
  $("#access").innerHTML =
    `<form class="stack" data-form="${signup ? "signup" : "login"}">
 <div><h1>${signup ? "Create an account" : "Welcome back"}</h1><p>${signup ? 'Already have an account? <a href="#login" class="link">Log in</a>' : 'New to ConnectSphere? <a href="#signup" class="link">Create an account</a>'}</p></div>
 ${signup ? '<label>Full name<input name="displayName" autocomplete="name" placeholder="Your full name" maxlength="60" required></label><label>Email address<input type="email" name="email" autocomplete="email" placeholder="you@example.com" required></label>' : ""}
 <label>Username<input name="handle" autocomplete="username" placeholder="Your handle" pattern="[a-zA-Z0-9_]{3,32}" title="3–32 letters, numbers or underscores" required></label>
 <label>Password<input type="password" name="password" autocomplete="${signup ? "new" : "current"}-password" placeholder="${signup ? "At least 10 characters" : "Enter password"}" minlength="10" maxlength="72" required></label>
 <button class="primary">${signup ? "Create account" : "Log in"} ${icon("arrow-right")}</button><div class="danger" role="alert"></div></form>`;
}
function settings() {
  return `<div class="narrow stack"><h1>Profile & settings</h1>${panel(
    "Public profile",
    `<form data-form="avatar" class="row wrap">${avatar(user)}${upload("Change photo")}<button class="outline" hidden>Save photo</button></form>
 <form data-form="settings" class="stack"><label>Display name<input required maxlength="60" name="displayName" value="${esc(user.displayName)}"></label>
 <label>Bio<textarea name="bio" maxlength="500">${esc(me.profile.bio)}</textarea></label>
 <div class="muted">@${esc(user.handle)} · ${esc(me.email)}</div>
 <h2>Appearance & privacy</h2>${[
   ["dark", "Use dark theme"],
   ["followersOnly", "Only followers can message me"],
   ["hideStatus", "Hide online status and typing indicators"],
 ]
   .map(
     ([k, text]) =>
       `<label class="between">${text}<input type="checkbox" name="${k}" ${me[k] ? "checked" : ""}></label>`,
   )
   .join("")}
 <button class="primary">Save changes</button></form>`,
  )}${btn("logout", "box-arrow-right", "Log out", "outline", "Log out")}</div>`;
}
async function profile() {
  const id = Number(arg) || user.id,
    own = id === user.id;
  const [p, list, friends, activity] = await Promise.all([
    api("users/" + id),
    api("posts?author=" + id + "&page=" + page),
    api("users/" + id + "/following"),
    api("users/" + id + "/activity"),
  ]);
  const images = activity.photos;
  const summary = Object.entries(activity.totals)
    .sort()
    .map(
      ([k, v]) =>
        `<div>${icon({ likes: "heart", comments: "chat", posts: "layers" }[k])}<b>${v}</b><small>${k}</small></div>`,
    )
    .join("");
  return `<div class="stack"><section class="card profile"><div class="cover"></div><div class="identity row">${avatar(p.user)}
 <div class="grow"><div class="between wrap"><h1>${esc(p.user.displayName)}</h1><div class="row">
 ${own ? '<a class="primary row" href="#settings">Edit profile</a>' : btn("follow", p.followed ? "person-check" : "person-plus", "Toggle follow", p.followed ? "outline" : "primary", p.followed ? "Following" : "Follow") + link("messages/" + id, "chat-dots", "Message")}</div></div>
 <small>@${esc(p.user.handle)}</small><p class="body">${esc(p.bio)}</p>
 <div class="row wrap">${["followers", "following"].map((k) => `<button data-action="${k}">${p[k]} ${k}</button>`).join("")}</div></div></div></section>
 <div class="dashboard"><div class="stack"><section class="card summary">${summary}</section><h2>${own ? "Your posts" : "Posts"}</h2>${posts(list)}</div>
 <div class="stack">${panel("Following", people(friends.slice(0, 5)) || "<small>No connections yet.</small>")}
 ${panel("Recent photos", images.length ? `<div class="gallery">${images.map((p) => `<a href="#post/${p.id}"><img src="/api/photos/${p.photo}" alt="Open photo post"></a>`).join("")}</div>` : "<small>Photo posts appear here.</small>")}</div></div></div>`;
}
async function explore() {
  const root = "explore/" + encodeURIComponent(arg),
    tab = filter || "posts";
  if (!arg && !filter) {
    const [hot, side] = await Promise.all([api("trending"), sidebar(true)]);
    return `<div class="dashboard"><div class="stack"><h1>Explore</h1><form class="row" data-form="find"><input name="query" type="search" required placeholder="Search posts, people or #topics" aria-label="Search all"><button class="primary">Search</button></form>
${tabs(
  [
    ["explore", "Trending"],
    ["explore//posts", "Latest"],
    ["explore//people", "People"],
    ["explore//groups", "Communities"],
  ],
  "explore",
)}
<div class="mobile-discover">${side}</div><h2>Trending posts</h2>${posts(hot)}</div><div class="desktop-discover">${side}</div></div>`;
  }
  const path =
    { posts: "posts", people: "users", groups: "communities" }[tab] || "posts";
  const results = await api(
    path + "?q=" + encodeURIComponent(arg) + "&page=" + page,
  );
  return `<div class="narrow stack"><h1>${arg ? "Results for “" + esc(arg) + "”" : "Explore"}</h1>
 ${tabs(
   ["posts", "people", "groups"].map((k, i) => [
     root + "/" + k,
     ["Posts", "People", "Communities"][i],
   ]),
   root + "/" + tab,
 )}
 ${!results.length ? empty("search", "Nothing found", "Try another name or keyword.") : tab === "posts" ? posts(results) : panel(tab === "people" ? "People" : "Communities", tab === "people" ? people(results) : results.map(group).join("")) + pager(results)}</div>`;
}
async function communities() {
  const list = await api("communities?page=" + page);
  return `<div class="stack"><div class="between wrap"><h1>Communities</h1>${btn("newgroup", "plus-lg", "Create community", "primary", "New community")}</div>
 <div class="grid">${list.map((c) => `<div class="stack card">${group(c)}<p>${esc(c.description)}</p><a class="link" href="#community/${c.id}">${c.joined ? "Joined · " : ""}View community →</a></div>`).join("")}</div>${list.length ? pager(list) : empty("people", "Start a community", "Create a space for people who share your interests.")}</div>`;
}
async function community() {
  const c = await api("communities/" + Number(arg));
  return `<div class="narrow stack"><section class="card stack"><div class="between">${group(c)}${c.owner.id === user.id ? "<small>Owner</small>" : btn("membership", "people", c.joined ? "Leave" : "Join", c.joined ? "outline" : "primary", c.joined ? "Leave" : "Join")}</div>
 <p>${esc(c.description)}</p><small>Created by @${esc(c.owner.handle)}</small></section>${c.joined ? composer(c.id) : ""}${posts(await api("posts?circle=" + c.id + "&page=" + page))}</div>`;
}
async function notifications() {
  const list = await collect("notifications"),
    labels = {
      follow: "followed you",
      comment: "commented on your post",
      reply: "replied to your comment",
      share: "shared your post",
      like: "liked your post",
    };
  const types = [
    ["", "View all"],
    ["comment", "Comments"],
    ["follow", "Followers"],
    ["like", "Likes"],
    ["share", "Shares"],
  ];
  const by = (k) =>
    list.filter(
      (n) => !k || n.kind === k || (k === "comment" && n.kind === "reply"),
    );
  const items = by(arg);
  return `<div class="narrow card stack"><div class="between wrap"><h1>Your notifications</h1>${btn("readall", "check2-all", "Mark all as read", "link", "Mark all as read")}</div>
 ${tabs(
   types.map(([k, t]) => ["notifications/" + k, t + " " + by(k).length]),
   "notifications/" + arg,
 )}
 ${
   items
     .slice(20 * page, 20 * page + 20)
     .map(
       (
         n,
       ) => `<button class="notification row" data-action="notice" data-id="${n.id}" data-path="${n.postId ? "post/" + n.postId : "profile/" + n.actor.id}">${avatar(n.actor)}
 <span class="grow"><b>@${esc(n.actor.handle)}</b> ${labels[n.kind]}<br><small>${!n.postId && n.kind !== "follow" ? "Post removed · " : ""}${date(n.createdAt)} · ${clock(n.createdAt)}</small></span><time>${ago(n.createdAt)}</time>${n.seen ? "" : '<i class="dot"></i>'}</button>`,
     )
     .join("") ||
   empty("bell", "You’re all caught up", "New activity will appear here.")
 }${pager(items, items.length > (page+1)*20)}</div>`;
}
async function admin() {
  const [stats, list, week] = await Promise.all([
    api("admin/stats"),
    api("posts?page=" + page),
    api("admin/week"),
  ]);
  const days = Object.keys(week).map((t) => new Date(t + "T12:00:00"));
  const counts = Object.values(week);
  const ratio =
    stats.posts + stats.comments
      ? Math.round((100 * stats.posts) / (stats.posts + stats.comments))
      : 0;
  return `<div class="stack"><h1>Admin dashboard</h1><div class="metrics">${Object.entries(
    stats,
  )
    .sort()
    .map(([k, v]) => `<div class="card"><span>${k}</span><h1>${v}</h1></div>`)
    .join("")}</div>
 <div class="dashboard">${panel("Posts this week", `<small>All posts created in the last seven days · UTC</small><div class="chart">${days.map((d, i) => `<div>${counts[i]}<i style="height:${Math.max(2, (120 * counts[i]) / Math.max(1, ...counts))}px"></i>${date(d)}</div>`).join("")}</div>`)}
 ${panel("Content mix", `<div class="ring" style="--ratio:${ratio}%"><b>${ratio}%</b></div><small>Posts · ${ratio}% of all posts and comments</small>`)}</div>
 <h2>Post moderation</h2>${posts(list)}</div>`;
}

const rich = (text) =>
  esc(text).replace(
    /(?<!&)#[\p{L}\p{N}_]+/gu,
    (tag) =>
      `<a class="link" href="#explore/${encodeURIComponent(tag)}">${tag}</a>`,
  );
async function sidebar(exploring = false) {
  const d = await api("discover");
  return `<aside class="side stack">
 ${panel("Trending topics", d.topics.map((t) => `<a class="between topic" href="#explore/${encodeURIComponent(t.name)}"><b>${esc(t.name)}</b><small>${t.count} post${t.count === 1 ? "" : "s"}</small></a>`).join("") || "<small>Start a topic by adding a #hashtag to your post.</small>", icon("graph-up-arrow"))}
 ${panel("Suggested people", people(d.users) || "<small>New suggestions will appear here.</small>", '<a class="link" href="#explore//people">See all</a>')}
 ${panel(exploring ? "Recommended communities" : "Communities", d.groups.map(group).join("") || "<small>Start a community for your interests.</small>", '<a class="link" href="#communities">View all</a>')}
 </aside>`;
}
const other = (m) => (m.sender.id === user.id ? m.recipient : m.sender);
function message(m) {
  return `<div class="line ${m.sender.id === user.id ? "mine" : ""}" data-message="${m.id}"><div>${esc(m.body)}</div><time>${clock(m.createdAt)}</time></div>`;
}
function contact(u, m) {
  return `<div class="contact ${u.id === Number(arg) ? "chosen" : ""}" data-peer="${u.id}">${person(u, m ? esc(m.body) : "", "messages/" + u.id)}<small>${m ? ago(m.createdAt) : ""}</small></div>`;
}
async function messages() {
  const id = Number(arg);
  const [inbox, users, profile] = await Promise.all([
    collect("messages"),
    api("users"),
    id ? api("users/" + id) : null,
  ]);
  const contacts = new Map();
  for (const m of inbox)
    if (!contacts.has(other(m).id))
      contacts.set(other(m).id, contact(other(m), m));
  for (const u of users)
    if (u.id !== user.id && !contacts.has(u.id)) contacts.set(u.id, contact(u));
  const u = profile?.user;
  let day = "";
  const history = inbox
    .filter((m) => other(m).id === id)
    .reverse()
    .map((m) => {
      const label = date(m.createdAt),
        divider = day === label ? "" : `<small class="day">${label}</small>`;
      day = label;
      return divider + message(m);
    })
    .join("");
  return `<div class="chat ${u ? "open" : ""}"><section class="card directory"><h2>Messages</h2><input type="search" id="lookup" placeholder="Search people" aria-label="Search people"><div id="contacts">${[...contacts.values()].join("") || "<small>No contacts yet</small>"}</div></section>
 <section class="card conversation">${
   u
     ? `<div class="row chathead">${btn("back", "arrow-left", "Back", "mobile")}${person(u, u.online == null ? "Status hidden" : u.online ? "Online" : "Offline")}<small id="typing"></small></div>
 <div id="history">${history}</div>
 <form data-form="chat" class="row"><input autocomplete="off" name="body" maxlength="2000" placeholder="Type your message…" aria-label="Message" required><button class="primary" aria-label="Send message">${icon("send")}</button></form>`
     : empty(
         "chat-dots",
         "Your conversations",
         "Choose someone to start chatting.",
       )
 }</section></div>`;
}
function append(m) {
  const box = $("#history");
  if (
    !box ||
    other(m).id !== Number(arg) ||
    $('[data-message="' + m.id + '"]', box)
  )
    return;
  box.insertAdjacentHTML("beforeend", message(m));
  box.scrollTop = box.scrollHeight;
  $("#typing").textContent = "";
}
async function updatePresence() {
  if (
    document.hidden ||
    route !== "messages" ||
    !Number(arg) ||
    !$(".chathead")
  )
    return;
  const header = $(".chathead .person");
  try {
    const { user: u } = await api("users/" + Number(arg));
    if (header.isConnected)
      header.outerHTML = person(
        u,
        u.online == null ? "Status hidden" : u.online ? "Online" : "Offline",
      );
  } catch {}
}
let syncVersion = 0;
async function syncNotices() {
  const version = ++syncVersion;
  try {
    const count = await api("notifications/unread");
    if (version !== syncVersion) return;
    me.unread = count;
    const bell = $('#tools [href="#notifications"]');
    bell.innerHTML = icon("bell") + (count ? `<span class="badge">${count}</span>` : "");
    if (route === "notifications" && !modal.open) await render(false);
  } catch (error) {
    toast(error.message);
  }
}
function live() {
  client = new StompJs.Client({
    brokerURL:
      (location.protocol === "https:" ? "wss://" : "ws://") +
      location.host +
      "/ws",
    reconnectDelay: 3500,
  });
  client.onConnect = () => {
    client.subscribe("/user/queue/events", (frame) => {
      const { type, data } = JSON.parse(frame.body);
      if (type === "notification" || type === "read") {
        if (type === "notification") toast("@" + data.actor.handle + " · " + data.kind);
        syncNotices();
      }
      if (type === "message") {
        append(data);
        if ($("#contacts")) {
          const u = other(data);
          $('[data-peer="' + u.id + '"]')?.remove();
          $("#contacts").insertAdjacentHTML("afterbegin", contact(u, data));
        }
        if (
          data.sender.id !== user.id &&
          !(route === "messages" && Number(arg) === data.sender.id)
        )
          toast("Message from " + data.sender.displayName);
      }
      if (type === "typing" && $("#typing") && data.senderId === Number(arg)) {
        const node = $("#typing");
        node.textContent = data.typing ? "Typing…" : "";
        clearTimeout(typingTimer);
        typingTimer = setTimeout(() => (node.textContent = ""), 3000);
      }
    });
    syncNotices();
    if (route === "messages" && $("#history")) {
      const peer = Number(arg);
      collect("messages?peer=" + peer).then(history => {
        if (route === "messages" && Number(arg) === peer) history.reverse().forEach(append);
      }).catch(e => toast(e.message));
    }
  };
  client.activate();
}
let lastTyped = 0,
  searchId = 0;
document.addEventListener("input", async (e) => {
  const t = e.target;
  if (t.matches(".composer textarea")) {
    t.style.height = "auto";
    t.style.height = Math.min(300, t.scrollHeight) + "px";
  }
  if (
    t.form?.dataset.form === "chat" &&
    client.connected &&
    Date.now() - lastTyped > 1200
  ) {
    lastTyped = Date.now();
    client.publish({
      destination: "/app/typing",
      body: JSON.stringify({ recipientId: Number(arg), typing: true }),
      headers: { "content-type": "application/json" },
    });
  }
  if (t.id === "lookup") {
    const seq = ++searchId;
    try {
      const list = await api("users?q=" + encodeURIComponent(t.value));
      if (seq === searchId && t.isConnected)
        $("#contacts").innerHTML =
          list
            .filter((u) => u.id !== user.id)
            .map((u) => contact(u))
            .join("") || "<small>No matches</small>";
    } catch (e) {
      toast(e.message);
    }
  }
});
function navigate(path) {
  if (location.hash === "#" + path) return render();
  location.hash = path;
}
async function render(scroll = true) {
  if (auth) {
    access();
    return;
  }
  const current = ++version;
  modal.close();
  $("#rail").classList.remove("visible");
  const parts = location.hash.slice(1).split("/");
  route = parts[0] || "home";
  try {
    arg = decodeURIComponent(parts[1] || "");
  } catch {
    arg = "";
  }
  filter = parts[2] || "";
  page = Math.max(0, parseInt(parts[3]) || 0);
  const pages = {
    home,
    profile,
    settings,
    communities,
    community,
    explore,
    messages,
    notifications,
    admin,
    saved: async () =>
      `<div class="narrow stack"><h1>Bookmarks</h1>${posts(await api("posts?scope=saved&page=" + page))}</div>`,
    post: async () =>
      `<div class="narrow stack"><h1>Post</h1>${postCard(await api("posts/" + Number(arg)))}</div>`,
  };
  if (!Object.hasOwn(pages, route) || (route === "admin" && !me.admin)) {
    navigate("home");
    return;
  }
  shell();
  document.title = route[0].toUpperCase() + route.slice(1) + " · ConnectSphere";
  try {
    const html = await pages[route]();
    if (current !== version) return;
    if (page && !html.includes('data-action="prev"')) {
      navigate([route, encodeURIComponent(arg), filter].join("/"));
      return;
    }
    view.innerHTML = html;
    if (scroll) window.scrollTo(0, 0);
    if ($("#history")) $("#history").scrollTop = $("#history").scrollHeight;
    if (route === "post") await thread($(".post"));
  } catch (e) {
    if (current === version)
      view.innerHTML = empty(
        "exclamation-circle",
        "Unable to open this page",
        esc(e.message),
        '<a href="#home" class="link">Return home</a>',
      );
  }
}
async function refreshMe() {
  me = await api("me");
  user = me.profile.user;
  theme(me.dark);
  shell();
}

async function action(button) {
  const a = button.dataset.action,
    article = button.closest("article"),
    id = article?.dataset.id,
    path = "posts/" + id;
  switch (a) {
    case "menu":
      $("#rail").classList.toggle("visible");
      break;
    case "close":
      modal.close();
      break;
    case "logout":
      await send("logout");
      await client.deactivate();
      location.replace("/");
      break;
    case "theme":
      await api("me/theme?dark=" + !me.dark, "PUT");
      await refreshMe();
      if (route === "settings") $("input[name=dark]").checked = me.dark;
      break;
    case "create":
      $("#rail").classList.remove("visible");
      popup("Create post", composer());
      $("textarea", modal).focus();
      break;
    case "share":
      popup("Share post", composer("", id));
      break;
    case "like":
    case "bookmark": {
      const on = button.classList.contains(a === "like" ? "liked" : "active");
      await api(path + "/" + a, on ? "DELETE" : "PUT");
      const updated = await api(path);
      const temp = document.createElement("div");
      temp.innerHTML = postCard(updated);
      $(".actions", article).replaceWith($(".actions", temp));
      if (route === "saved" && a === "bookmark") await render(false);
      break;
    }
    case "comments": {
      const box = $(".thread", article);
      if (box.childElementCount) box.replaceChildren();
      else {
        await thread(article);
        $("input", box).focus();
      }
      break;
    }
    case "reply": {
      const f = $("form", article);
      f.dataset.parent = button.dataset.parent;
      $(".reply", f).innerHTML =
        `<small>Replying to @${esc(button.dataset.handle)}</small>${btn("cancelreply", "x", "Cancel reply")}`;
      $("input", f).focus();
      break;
    }
    case "cancelreply":
      delete button.form.dataset.parent;
      button.parentElement.replaceChildren();
      break;
    case "delete":
      if (confirm("Remove this post and hide its shares?")) {
        const admin = me.admin && route === "admin";
        if (me.admin && !admin) {
          const item = await api(path);
          await api(
            (item.post.author.id === user.id ? "" : "admin/") + path,
            "DELETE",
          );
        } else await api((admin ? "admin/" : "") + path, "DELETE");
        if (route === "post") navigate("home");
        else await render(false);
      }
      break;
    case "newgroup":
      popup(
        "New community",
        '<form class="stack" data-form="group"><label>Name<input name="name" maxlength="80" required></label><label>Description<textarea name="description" maxlength="500"></textarea></label><button class="primary">Create community</button></form>',
      );
      break;
    case "membership":
      await api(
        "communities/" + Number(arg) + "/membership",
        button.title === "Join" ? "PUT" : "DELETE",
      );
      await render(false);
      break;
    case "follow":
      await api(
        "users/" + Number(arg) + "/follow",
        button.textContent.trim() === "Follow" ? "PUT" : "DELETE",
      );
      await refreshMe();
      await render(false);
      break;
    case "followers":
    case "following":
      popup(
        a === "followers" ? "Followers" : "Following",
        `<div class="stack">${people(await collect("users/" + (Number(arg) || user.id) + "/" + a)) || "No connections yet."}</div>`,
      );
      break;
    case "readall":
      await api("notifications/seen", "PUT");
      await refreshMe();
      await render(false);
      break;
    case "notice":
      await api("notifications/" + button.dataset.id + "/seen", "PUT");
      await refreshMe();
      navigate(button.dataset.path);
      break;
    case "back":
      navigate("messages");
      break;
    case "next":
    case "prev":
      navigate(
        [
          route,
          encodeURIComponent(arg),
          filter,
          page + (a === "next" ? 1 : -1),
        ].join("/"),
      );
      break;
    case "clearphoto":
      button.closest("form").elements.file.value = "";
      button.parentElement.replaceChildren();
      break;
  }
}
document.addEventListener("click", async (e) => {
  const t = e.target;
  if (!t.closest("#rail,[data-action=menu]"))
    $("#rail")?.classList.remove("visible");
  if (t.closest("a")) {
    modal.close();
    $("#rail")?.classList.remove("visible");
  }
  const b = t.closest("button[data-action]");
  if (!b) return;
  b.disabled = true;
  try {
    await action(b);
  } catch (err) {
    toast(err.message);
  } finally {
    b.disabled = false;
  }
});
document.addEventListener("change", (e) => {
  const t = e.target;
  if (t.name !== "file" || !t.files.length) return;
  const file = t.files[0];
  if (file.size > 6 * 1024 * 1024 || !["image/jpeg", "image/png"].includes(file.type)) {
    toast("Choose a PNG or JPEG up to 6 MB.");
    t.value = "";
    $(".preview", t.form)?.replaceChildren();
    if (t.form.dataset.form === "avatar") $("button", t.form).hidden = true;
    return;
  }
  const box = $(".preview", t.form);
  if (!box) {
    $("button", t.form).hidden = false;
    $("button", t.form).textContent = "Save photo";
    return;
  }
  box.innerHTML = `<img class="media" alt="Post preview">${btn("clearphoto", "x-circle", "Remove photo", "", "Remove photo")}`;
  const img = $("img", box);
  img.onload = () => URL.revokeObjectURL(img.src);
  img.src = URL.createObjectURL(file);
});
async function submit(form) {
  const type = form.dataset.form,
    data = new FormData(form),
    d = Object.fromEntries(data);
  if (form.id === "search" || type === "find") {
    navigate(
      "explore/" +
        encodeURIComponent((d.query ?? $("input", form).value).trim()),
    );
    return;
  }
  switch (type) {
    case "signup":
    case "login":
      if (type === "signup") await send("register", d);
      await send(
        "login",
        new URLSearchParams({ username: d.handle, password: d.password }),
      );
      location.replace("/");
      return;
    case "post": {
      const originalId = Number(form.dataset.original) || null,
        circleId = Number(form.dataset.circle) || null;
      if (!d.body.trim() && !d.file?.size && !originalId)
        throw Error("Add text or a photo first.");
      if (d.file?.size) {
        if (circleId) data.append("circleId", circleId);
        await send("posts/photo", data);
      } else await send("posts", { body: d.body, originalId, circleId });
      modal.close();
      form.reset();
      if (circleId && page) navigate("community/" + circleId);
      else if (circleId || (route === "home" && !page)) await render();
      else navigate("home");
      toast(originalId ? "Post shared" : "Post published");
      break;
    }
    case "comment": {
      const article = form.closest("article"),
        path = "posts/" + article.dataset.id;
      await send(path + "/comments", {
        body: d.body,
        parentId: Number(form.dataset.parent) || null,
      });
      await thread(article);
      const temp = document.createElement("div");
      temp.innerHTML = postCard(await api(path));
      $(".actions", article).replaceWith($(".actions", temp));
      break;
    }
    case "settings":
      await api("me", "PUT", {
        ...d,
        dark: !!d.dark,
        hideStatus: !!d.hideStatus,
        followersOnly: !!d.followersOnly,
      });
      await refreshMe();
      toast("Changes saved");
      break;
    case "avatar":
      await send("me/avatar", data);
      await refreshMe();
      $(".avatar", form).outerHTML = avatar(user);
      $("button", form).hidden = true;
      toast("Photo updated");
      break;
    case "group": {
      const c = await send("communities", d);
      modal.close();
      navigate("community/" + c.id);
      break;
    }
    case "chat": {
      const m = await send("messages", {
        recipientId: Number(arg),
        body: d.body,
      });
      append(m);
      form.reset();
      $("input", form).focus();
      break;
    }
  }
}
document.addEventListener("submit", async (e) => {
  e.preventDefault();
  const f = e.target,
    b = e.submitter;
  if (b) b.disabled = true;
  try {
    await submit(f);
  } catch (error) {
    if (auth) $("[role=alert]").textContent = error.message;
    else toast(error.message);
  } finally {
    if (b) b.disabled = false;
  }
});
async function start() {
  csrf = await api("csrf");
  if (!auth) {
    await refreshMe();
    live();
    setInterval(updatePresence, 15000);
  }
  await render();
  window.addEventListener("hashchange", () => render());
}
start().catch((e) => toast(e.message));

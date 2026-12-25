package social.sphere;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=${TEST_DB_URL:jdbc:h2:mem:sphere;MODE=MySQL;DB_CLOSE_DELAY=-1}",
    "spring.datasource.username=${TEST_DB_USER:sa}",
    "spring.datasource.password=${TEST_DB_PASSWORD:}"
})
@AutoConfigureMockMvc
class ApiTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired Accounts accounts;

  @Test
  void shellAndDiscovery() throws Exception {
    mvc.perform(get("/")).andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"auth\"")));
    signup("designer");
    mvc.perform(get("/").with(user("designer"))).andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"shell\"")));
    long postId = ok(call("designer", post("/api/posts"),
        "{\"body\":\"#Sketch #sketch\"}")).at("/post/id").asLong();
    assertEquals(1, ok(call("designer", get("/api/discover"), "")).at("/topics/0/count").asInt());
    assertTrue(ok(call("designer", get("/api/trending"), "")).size() > 0);
    ok(call("designer", delete("/api/posts/" + postId), ""));
    assertTrue(ok(call("designer", get("/api/discover"), "")).get("topics").isEmpty());
  }

  @Test
  void photoAccess() throws Exception {
    signup("photographer");
    var bytes = new java.io.ByteArrayOutputStream();
    javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(5, 4, 1), "png", bytes);
    var auth = user("photographer");
    mvc.perform(multipart("/api/me/avatar").file("file", new byte[]{1,2,3})
        .with(auth).with(csrf())).andExpect(status().isBadRequest());
    var item = ok(mvc.perform(multipart("/api/posts/photo").file("file", bytes.toByteArray())
        .param("body", "Photo").with(auth).with(csrf())));
    String path = "/api/photos/" + item.at("/post/photo").asLong();
    mvc.perform(get(path)).andExpect(status().isUnauthorized());
    mvc.perform(get(path).with(auth)).andExpect(content().contentType("image/jpeg"));
    ok(call("photographer", delete("/api/posts/" + item.at("/post/id").asLong()), ""));
    mvc.perform(get(path).with(auth)).andExpect(status().isNotFound());
  }

  ResultActions call(
      String name,
      org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req,
      String body)
      throws Exception {
    if (name != null) req.with(user(name));
    return mvc.perform(req.with(csrf()).contentType("application/json").content(body));
  }

  JsonNode ok(ResultActions action) throws Exception {
    return json.readTree(
        action.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
  }

  long signup(String name) throws Exception {
    return ok(call(
            null,
            post("/api/register"),
            "{\"handle\":\""
                + name
                + "\",\"displayName\":\"Test\",\"email\":\""
                + name
                + "@example.org\",\"password\":\"testing12345\"}"))
        .get("id")
        .asLong();
  }

  @Test
  void authentication() throws Exception {
    mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/csrf")).andExpect(jsonPath("$.token").isNotEmpty());
    mvc.perform(post("/api/register")).andExpect(status().isForbidden());
    call(null, post("/api/register"), "{}").andExpect(status().isBadRequest());
    signup("loginuser");
    assertNotEquals("testing12345", accounts.findByHandle("loginuser").orElseThrow().passwordHash);
    mvc.perform(
            post("/api/login")
                .with(csrf())
                .param("username", "loginuser")
                .param("password", "wrong"))
        .andExpect(status().isUnauthorized());
    var session =
        mvc.perform(
                post("/api/login")
                    .with(csrf())
                    .param("username", "LOGINUSER")
                    .param("password", "testing12345"))
            .andExpect(status().isNoContent())
            .andReturn()
            .getRequest()
            .getSession();
    mvc.perform(get("/api/me").session((org.springframework.mock.web.MockHttpSession) session))
        .andExpect(jsonPath("$.profile.user.handle").value("loginuser"))
        .andExpect(jsonPath("$.passwordHash").doesNotExist());
  }

  @Test
  void timeline() throws Exception {
    long alice = signup("alice");
    signup("bobby");
    String follow = "/api/users/" + alice + "/follow";
    ok(call("bobby", put(follow), ""));
    ok(call("bobby", put(follow), ""));
    long id =
        ok(call("alice", post("/api/posts"), "{\"body\":\"Blue ocean\"}")).at("/post/id").asLong();
    String path = "/api/posts/" + id;
    assertEquals(
        id, ok(call("bobby", get("/api/posts?scope=feed&q=ocean"), "")).at("/0/post/id").asLong());
    for (String link : new String[] {"/like", "/bookmark"}) ok(call("bobby", put(path + link), ""));
    assertEquals(1, ok(call("bobby", get("/api/posts?scope=saved"), "")).at("/0/likes").asInt());
    assertEquals(0, ok(call("alice", get("/api/posts?scope=saved"), "")).size());
    long parent =
        ok(call("bobby", post(path + "/comments"), "{\"body\":\"Nice\"}")).get("id").asLong();
    String reply = "{\"body\":\"Thanks\",\"parentId\":" + parent + "}";
    ok(call("alice", post(path + "/comments"), reply));
    long share =
        ok(call("bobby", post("/api/posts"), "{\"body\":\"\",\"originalId\":" + id + "}"))
            .at("/post/id")
            .asLong();
    call("alice", post("/api/posts/" + share + "/comments"), reply)
        .andExpect(status().isBadRequest());
    assertEquals(4, ok(call("alice", get("/api/notifications"), "")).size());
    call("bobby", delete(path), "").andExpect(status().isForbidden());
    call("bobby", get("/api/admin/stats"), "").andExpect(status().isForbidden());
    Account moderator = accounts.findByHandle("alice").orElseThrow();
    moderator.admin = true;
    accounts.save(moderator);
    mvc.perform(delete("/api/admin/posts/" + id).with(user("alice").roles("ADMIN")).with(csrf()))
        .andExpect(status().isOk());
    moderator.admin = false;
    accounts.save(moderator);
    mvc.perform(get("/api/admin/stats").with(user("alice").roles("ADMIN")))
        .andExpect(status().isForbidden());
    call("bobby", get("/api/posts/" + share), "").andExpect(status().isNotFound());
    ok(call("bobby", delete(follow), ""));
  }

  @Test
  void noticeOwnershipAndPrivacy() throws Exception {
    long a = signup("reader");
    signup("creator");
    ok(call("creator", put("/api/users/"+a+"/follow"), ""));
    String notices = "/api/notifications";
    long id = ok(call("reader",get(notices),"")).at("/0/id").asLong();
    String seen = notices+"/"+id+"/seen";
    call("creator",put(seen),"").andExpect(status().isForbidden());
    assertEquals(1, ok(call("reader",get(notices+"/unread"),"")).asInt());
    ok(call("reader",put(seen),""));
    assertEquals(0, ok(call("reader",get(notices+"/unread"),"")).asInt());
    long post = ok(call("reader",post("/api/posts"),"{\"body\":\"Example\"}")).at("/post/id").asLong();
    ok(call("creator",put("/api/posts/"+post+"/like"),""));
    ok(call("reader",delete("/api/posts/"+post),""));
    assertTrue(ok(call("reader",get(notices),"")).at("/0/postId").isNull());
    ok(call("reader",put(notices+"/seen"),""));
    assertEquals(0,ok(call("reader",get("/api/me"),"")).get("unread").asInt());
    ok(call("reader",put("/api/me"),"{\"displayName\":\"Reader\",\"bio\":\"\",\"dark\":false,\"hideStatus\":true,\"followersOnly\":true}"));
    ok(call("reader",put("/api/me/theme?dark=true"),""));
    var settings = ok(call("reader",get("/api/me"),""));
    for (String key : new String[]{"dark","hideStatus","followersOnly"}) assertTrue(settings.get(key).asBoolean());
  }

  @Test
  void invalidInputsAndSessionBoundaries() throws Exception {
    signup("boundary");
    mvc.perform(get("/ws")).andExpect(status().isUnauthorized());
    mvc.perform(get("/").with(user("boundary")))
        .andExpect(header().exists("Content-Security-Policy"));
    mvc.perform(post("/api/posts").with(user("boundary")).contentType("application/json")
        .content("{\"body\":\"test\"}")).andExpect(status().isForbidden());
    for (String body : new String[]{"{", "{}", "{\"body\":\"  \"}", "{\"body\":\""+"a".repeat(3001)+"\"}"})
      call("boundary",post("/api/posts"),body).andExpect(status().isBadRequest());
    call("boundary",get("/api/posts?page=-1"),"").andExpect(status().isBadRequest());
    call("boundary",post("/api/messages"),"{}").andExpect(status().isBadRequest());
    call(null,post("/api/register"),"{\"handle\":\"BOUNDARY\",\"email\":\"different@example.com\",\"displayName\":\"Example\",\"password\":\"testing12345\"}")
        .andExpect(status().isConflict());
  }

  @Test
  void privacy() throws Exception {
    signup("sender");
    long peer = signup("peer");
    signup("other");
    ok(
        call(
            "peer",
            put("/api/me"),
            "{\"displayName\":\"Peer\",\"bio\":\"Hi\",\"dark\":true,\"hideStatus\":true,\"followersOnly\":true}"));
    String body = "{\"recipientId\":" + peer + ",\"body\":\"hello\"}";
    call("sender", post("/api/messages"), body).andExpect(status().isForbidden());
    ok(call("sender", put("/api/users/" + peer + "/follow"), ""));
    ok(call("sender", post("/api/messages"), body));
    assertEquals("hello", ok(call("peer", get("/api/messages"), "")).at("/0/body").asText());
    assertEquals(0, ok(call("other", get("/api/messages?peer=" + peer), "")).size());
  }

  @Test
  void membership() throws Exception {
    signup("owner");
    signup("guest");
    long id =
        ok(call(
                "owner",
                post("/api/communities"),
                "{\"name\":\"Java\",\"description\":\"Developers\"}"))
            .get("id")
            .asLong();
    String draft = "{\"body\":\"Welcome\",\"circleId\":" + id + "}";
    call("guest", post("/api/posts"), draft).andExpect(status().isForbidden());
    ok(call("guest", put("/api/communities/" + id + "/membership"), ""));
    ok(call("guest", post("/api/posts"), draft));
    assertEquals(1, ok(call("owner", get("/api/posts?scope=feed&circle=" + id), "")).size());
  }

  @org.springframework.boot.test.web.server.LocalServerPort int port;

  class Client implements WebSocket.Listener, AutoCloseable {
    final BlockingQueue<String> frames = new LinkedBlockingQueue<>();
    final StringBuilder buffer = new StringBuilder();
    final WebSocket ws;
    final HttpClient http;
    final CountDownLatch closed = new CountDownLatch(1);

    public CompletionStage<?> onClose(WebSocket socket, int code, String reason) {
      closed.countDown();
      return null;
    }

    Client(String handle) throws Exception {
      String url = "http://localhost:" + port;
      CookieManager cookies = new CookieManager();
      http = HttpClient.newBuilder().cookieHandler(cookies).build();
      String csrf =
          http.send(
                  HttpRequest.newBuilder(URI.create(url + "/api/csrf")).build(),
                  HttpResponse.BodyHandlers.ofString())
              .body();
      var login =
          HttpRequest.newBuilder(URI.create(url + "/api/login"))
              .header("X-CSRF-TOKEN", json.readTree(csrf).get("token").asText())
              .header("Content-Type", "application/x-www-form-urlencoded")
              .POST(
                  HttpRequest.BodyPublishers.ofString(
                      "username=" + handle + "&password=testing12345"))
              .build();
      assertEquals(204, http.send(login, HttpResponse.BodyHandlers.discarding()).statusCode());
      String cookie =
          cookies.getCookieStore().getCookies().stream()
              .filter(c -> c.getName().equals("JSESSIONID"))
              .findFirst()
              .orElseThrow()
              .getValue();
      ws =
          HttpClient.newHttpClient()
              .newWebSocketBuilder()
              .header("Cookie", "JSESSIONID=" + cookie)
              .buildAsync(URI.create("ws://localhost:" + port + "/ws"), this)
              .get(5, TimeUnit.SECONDS);
      ws.sendText("CONNECT\naccept-version:1.2\nhost:localhost\n\n\0", true).join();
      assertTrue(next().startsWith("CONNECTED"));
      ws.sendText("SUBSCRIBE\nid:events\ndestination:/user/queue/events\n\n\0", true).join();
    }

    public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
      buffer.append(data);
      if (last) {
        frames.add(buffer.toString());
        buffer.setLength(0);
      }
      socket.request(1);
      return null;
    }

    String next() throws Exception {
      String frame = frames.poll(5, TimeUnit.SECONDS);
      assertNotNull(frame, "Timed out waiting for STOMP frame");
      return frame;
    }

    void send(String path, String body) {
      ws.sendText(
              "SEND\ndestination:/app/"
                  + path
                  + "\ncontent-type:application/json\n\n"
                  + body
                  + "\0",
              true)
          .join();
    }

    public void close() {
      if (!ws.isOutputClosed()) ws.sendClose(1000, "done").join();
    }
  }

  @Test
  void logoutClosesSocket() throws Exception {
    signup("signout");
    try (Client c = new Client("signout")) {
      String url = "http://localhost:" + port + "/api/";
      var csrf =
          c.http.send(
              HttpRequest.newBuilder(URI.create(url + "csrf")).build(),
              HttpResponse.BodyHandlers.ofString());
      var logout =
          HttpRequest.newBuilder(URI.create(url + "logout"))
              .header("X-CSRF-TOKEN", json.readTree(csrf.body()).get("token").asText())
              .POST(HttpRequest.BodyPublishers.noBody())
              .build();
      assertEquals(204, c.http.send(logout, HttpResponse.BodyHandlers.discarding()).statusCode());
      assertTrue(c.closed.await(5, TimeUnit.SECONDS));
    }
  }

  @Test
  void liveEvents() throws Exception {
    long id = signup("listener");
    signup("writer");
    try (Client listener = new Client("listener");
        Client writer = new Client("writer")) {
      assertTrue(ok(call("writer", get("/api/users/" + id), "")).at("/user/online").asBoolean());
      ok(call("writer", put("/api/users/" + id + "/follow"), ""));
      assertTrue(listener.next().contains("\"notification\""));
      writer.send("typing", "{\"recipientId\":" + id + ",\"typing\":true}");
      assertTrue(listener.next().contains("\"typing\":true"));
      writer.send("chat", "{\"recipientId\":" + id + ",\"body\":\"live hello\"}");
      assertTrue(listener.next().contains("live hello"));
      assertTrue(writer.next().contains("live hello"));
    }
  }
}


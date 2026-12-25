package social.sphere;

import java.util.*;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@Transactional(readOnly = true)
class Discovery {
  private static final Pattern TAG = Pattern.compile("#[\\p{L}\\p{N}_]+");
  private final Network network;
  private final JdbcTemplate db;

  Discovery(Network network, JdbcTemplate db) {
    this.network = network;
    this.db = db;
  }

  @GetMapping("/api/users/{id}/activity")
  Object activity(@PathVariable long id) {
    network.account(id);
    String visible = """
        from posts p left join posts o on p.original_id=o.id
        where p.author_id=? and p.hidden=false and (o.id is null or o.hidden=false)
        """;
    var photos = db.query("select p.id, p.photo " + visible
        + " and p.photo is not null order by p.id desc limit 9",
        (rs, row) -> Map.of("id", rs.getLong(1), "photo", rs.getLong(2)), id);
    var totals = db.queryForObject("""
        select count(*),
          sum((select count(*) from reactions r where r.post_id=p.id)),
          sum((select count(*) from remarks c where c.post_id=p.id))
        """ + visible, (rs, row) -> Map.of("posts", rs.getLong(1), "likes", rs.getLong(2),
            "comments", rs.getLong(3)), id);
    return Map.of("photos", photos, "totals", totals);
  }

  @GetMapping("/api/admin/week")
  Object week() {
    java.time.LocalDate today = java.time.LocalDate.now(java.time.ZoneOffset.UTC);
    var days = new LinkedHashMap<String, Long>();
    for (int i=6; i>=0; i--) {
      var day = today.minusDays(i);
      days.put(day.toString(), db.queryForObject(
          "select count(*) from posts where created_at >= ? and created_at < ?",
          Long.class, java.sql.Timestamp.from(day.atStartOfDay().toInstant(java.time.ZoneOffset.UTC)),
          java.sql.Timestamp.from(day.plusDays(1).atStartOfDay().toInstant(java.time.ZoneOffset.UTC))));
    }
    return days;
  }

  @GetMapping("/api/discover")
  Object discover() {
    Account viewer = network.me();
    List<Long> users = db.queryForList("""
        select a.id from accounts a
        where a.id <> ? and not exists
        (select 1 from follows f where f.member_id=? and f.target_id=a.id)
        order by (select count(*) from follows f where f.target_id=a.id) desc, a.id desc limit 5
        """, Long.class, viewer.id, viewer.id);
    List<Long> groups = db.queryForList("""
        select c.id from circles c
        order by (select count(*) from memberships m where m.circle_id=c.id) desc, c.id desc limit 4
        """, Long.class);
    var recent = db.queryForList("""
        select p.body from posts p left join posts o on p.original_id=o.id
        where p.hidden=false and (o.id is null or o.hidden=false)
        order by p.id desc limit 200
        """, String.class);
    Map<String, Integer> tags = new TreeMap<>();
    for (String text : recent) {
      TAG.matcher(text.toLowerCase(Locale.ROOT)).results().map(m -> m.group())
          .filter(t -> t.length() <= 60).distinct().forEach(t -> tags.merge(t, 1, Integer::sum));
    }
    return Map.of(
        "users", users.stream().map(network::account).map(network::person).toList(),
        "groups", groups.stream().map(network::circle).map(c -> network.group(viewer,c)).toList(),
        "topics", tags.entrySet().stream().sorted(Map.Entry.<String,Integer>comparingByValue().reversed())
            .limit(6).map(e -> Map.of("name",e.getKey(),"count",e.getValue())).toList());
  }

  @GetMapping("/api/trending")
  Object trending() {
    Account viewer = network.me();
    List<Long> ids = db.queryForList("""
        select p.id from
          (select x.id from posts x left join posts o on x.original_id=o.id
           where x.hidden=false and (o.id is null or o.hidden=false)
           order by x.id desc limit 200) p
        order by ((select count(*) from reactions r where r.post_id=p.id)
                + (select count(*) from remarks c where c.post_id=p.id)
                + (select count(*) from posts s where s.original_id=p.id and s.hidden=false)) desc,
                p.id desc limit 12
        """,Long.class);
    return ids.stream().map(network::post).map(p -> network.entry(viewer,p)).toList();
  }
}

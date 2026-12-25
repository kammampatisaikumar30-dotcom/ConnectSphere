package social.sphere;

import java.io.*;
import java.awt.image.BufferedImage;
import java.sql.Statement;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import static social.sphere.Errors.*;

@RestController
@Transactional
@RequestMapping("/api")
class Photos {
  private final Network network;
  private final JdbcTemplate db;

  Photos(Network network, JdbcTemplate db) {
    this.network = network;
    this.db = db;
  }

  private long store(MultipartFile file, int limit) {
    byte[] bytes;
    try (var input = new MemoryCacheImageInputStream(file.getInputStream())) {
      var readers = ImageIO.getImageReaders(input);
      check(readers.hasNext());
      var reader = readers.next();
      try {
        reader.setInput(input);
        check(reader.getFormatName().matches("(?i)png|jpeg"));
        int w = reader.getWidth(0), h = reader.getHeight(0);
        check(w > 0 && h > 0 && (long) w * h <= 20000000 && Math.max(w,h) <= 10000);
        double scale = Math.min(1.0, (double) limit / Math.max(w,h));
        var image = new BufferedImage(Math.max(1,(int)(w*scale)), Math.max(1,(int)(h*scale)), BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        try {
          graphics.drawImage(reader.read(0), 0, 0, image.getWidth(), image.getHeight(), java.awt.Color.WHITE, null);
        } finally {
          graphics.dispose();
        }
        var out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", out);
        bytes = out.toByteArray();
      } finally {
        reader.dispose();
      }
    } catch (IOException | IllegalArgumentException e) {
      throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Invalid image");
    }
    var key = new GeneratedKeyHolder();
    db.update(connection -> {
      var statement = connection.prepareStatement("insert into photos(content) values(?)", Statement.RETURN_GENERATED_KEYS);
      statement.setBytes(1, bytes);
      return statement;
    }, key);
    return key.getKey().longValue();
  }

  @PostMapping("/me/avatar")
  void avatar(@RequestParam MultipartFile file) {
    Account a = network.me();
    Long previous = a.avatar;
    a.avatar = store(file,512);
    network.accounts.flush();
    if (previous != null) db.update("delete from photos where id=?", previous);
  }

  @PostMapping("/posts/photo")
  Object publish(@RequestParam MultipartFile file, @RequestParam String body, @RequestParam(required=false) Long circleId) {
    check(body.length() <= 3000);
    return network.publish(network.me(), body, circleId, null, store(file,1800));
  }

  @GetMapping(value="/photos/{id}", produces="image/jpeg")
  byte[] image(@PathVariable long id) {
    return db.query("select content from photos where id=? and (exists(select 1 from accounts where avatar=?) or exists(select 1 from posts where photo=? and hidden=false))",
        (rs,i) -> rs.getBytes(1), id,id,id).stream().findFirst().orElseThrow(Errors::missing);
  }
}

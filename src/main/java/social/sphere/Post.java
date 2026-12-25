package social.sphere;

import jakarta.persistence.*;

@Entity
@Table(name = "posts")
class Post extends Row {
  Long photo;
  @ManyToOne(optional = false)
  Account author;

  String body;

  @ManyToOne(optional = true)
  Circle circle;

  @ManyToOne(optional = true)
  Post original;

  boolean hidden;
}

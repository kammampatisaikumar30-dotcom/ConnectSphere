package social.sphere;

import jakarta.persistence.*;

@Entity
@Table(name = "bookmarks")
class Bookmark extends Row {
  @ManyToOne(optional = false)
  Account member;

  @ManyToOne(optional = false)
  Post post;
}

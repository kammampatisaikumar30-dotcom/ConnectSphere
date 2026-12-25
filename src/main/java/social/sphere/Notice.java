package social.sphere;

import jakarta.persistence.*;

@Entity
@Table(name = "notices")
class Notice extends Row {
  @ManyToOne(optional = false)
  Account actor;

  @ManyToOne(optional = false)
  Account recipient;

  String kind;

  @ManyToOne(optional = true)
  Post post;

  boolean seen;
}

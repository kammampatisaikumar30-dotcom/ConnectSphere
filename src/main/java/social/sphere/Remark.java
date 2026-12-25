package social.sphere;

import jakarta.persistence.*;

@Entity
@Table(name = "remarks")
class Remark extends Row {
  @ManyToOne(optional = false)
  Account author;

  @ManyToOne(optional = false)
  Post post;

  @ManyToOne(optional = true)
  Remark parent;

  String body;
}

package social.sphere;

import jakarta.persistence.*;

@Entity
@Table(name = "reactions")
class Reaction extends Row {
  @ManyToOne(optional = false)
  Account member;

  @ManyToOne(optional = false)
  Post post;
}

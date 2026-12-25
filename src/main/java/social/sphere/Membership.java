package social.sphere;

import jakarta.persistence.*;

@Entity
@Table(name = "memberships")
class Membership extends Row {
  @ManyToOne(optional = false)
  Account member;

  @ManyToOne(optional = false)
  Circle circle;
}

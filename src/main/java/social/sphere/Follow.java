package social.sphere;

import jakarta.persistence.*;

@Entity
@Table(name = "follows")
class Follow extends Row {
  @ManyToOne(optional = false)
  Account member;

  @ManyToOne(optional = false)
  Account target;
}

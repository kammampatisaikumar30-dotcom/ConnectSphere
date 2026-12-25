package social.sphere;

import jakarta.persistence.*;

@Entity
@Table(name = "circles")
class Circle extends Row {
  String name;
  String description;

  @ManyToOne(optional = false)
  Account owner;
}

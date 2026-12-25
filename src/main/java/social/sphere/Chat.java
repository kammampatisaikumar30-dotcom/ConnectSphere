package social.sphere;

import jakarta.persistence.*;

@Entity
@Table(name = "chats")
class Chat extends Row {
  @ManyToOne(optional = false)
  Account sender;

  @ManyToOne(optional = false)
  Account recipient;

  String body;
}

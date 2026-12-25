package social.sphere;

import jakarta.persistence.*;

@Entity
@org.hibernate.annotations.DynamicUpdate
@Table(name = "accounts")
class Account extends Row {
  Long avatar;
  String handle;
  String email;
  String passwordHash;
  String displayName;
  String bio;
  boolean dark;
  boolean hideStatus;
  boolean followersOnly;
  boolean admin;
}

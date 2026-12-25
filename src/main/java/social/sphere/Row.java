package social.sphere;

import jakarta.persistence.*;
import java.time.Instant;

@MappedSuperclass
abstract class Row {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  Instant createdAt = Instant.now();
}

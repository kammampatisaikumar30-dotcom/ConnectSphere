package social.sphere;

import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;

class AuthRateLimitTest {
  @Test
  void budgetAppliesToAuthenticationOnly() throws Exception {
    var filter = new AuthRateLimit(Clock.fixed(Instant.EPOCH, ZoneOffset.UTC), 1);
    for (String path : new String[]{"/api/login", "/api/register"}) {
      var first = new MockHttpServletResponse();
      filter.doFilter(new MockHttpServletRequest("POST", path), first, new MockFilterChain());
      assertEquals(200, first.getStatus());
      var second = new MockHttpServletResponse();
      filter.doFilter(new MockHttpServletRequest("POST", path), second, new MockFilterChain());
      assertEquals(429, second.getStatus());
      assertEquals("60", second.getHeader("Retry-After"));
    }
    var normal = new MockHttpServletResponse();
    filter.doFilter(new MockHttpServletRequest("POST", "/api/posts"), normal, new MockFilterChain());
    assertEquals(200, normal.getStatus());
  }
}

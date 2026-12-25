package social.sphere;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import org.springframework.web.filter.OncePerRequestFilter;

/** Single-node, bounded per-address budget for expensive authentication operations. */
final class AuthRateLimit extends OncePerRequestFilter {
  private final Clock clock;
  private final int limit;
  private final Map<String, Integer> counts = new HashMap<>();
  private long window;

  AuthRateLimit(Clock clock, int limit) {
    this.clock = clock;
    this.limit = limit;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    String path = request.getRequestURI().substring(request.getContextPath().length());
    return !"POST".equals(request.getMethod())
        || !("/api/login".equals(path) || "/api/register".equals(path));
  }

  private synchronized int retryAfter(String key) {
    long now = clock.instant().getEpochSecond();
    if (window != now / 60) {
      counts.clear();
      window = now / 60;
    }
    int used = counts.getOrDefault(key, 0);
    if (used >= limit || (used == 0 && counts.size() >= 32768)) {
      return (int) (60 - now % 60);
    }
    counts.put(key, used + 1);
    return 0;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
      FilterChain chain) throws IOException, ServletException {
    int seconds = retryAfter(request.getRemoteAddr() + "|" + request.getRequestURI());
    if (seconds > 0) {
      response.setStatus(429);
      response.setIntHeader("Retry-After", seconds);
      response.setContentType("application/json");
      response.getWriter().write("{\"error\":\"Too many requests. Please wait a minute.\"}");
      return;
    }
    chain.doFilter(request, response);
  }
}

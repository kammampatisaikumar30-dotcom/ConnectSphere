package social.sphere;

import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.*;

@Component
class Presence {
  private final ConcurrentHashMap<String, String> sessions = new ConcurrentHashMap<>();

  @EventListener
  void connected(SessionConnectedEvent e) {
    if (e.getUser() != null)
      sessions.put(
          SimpMessageHeaderAccessor.getSessionId(e.getMessage().getHeaders()),
          e.getUser().getName());
  }

  @EventListener
  void disconnected(SessionDisconnectEvent e) {
    sessions.remove(e.getSessionId());
  }

  boolean online(String handle) {
    return sessions.containsValue(handle);
  }
}

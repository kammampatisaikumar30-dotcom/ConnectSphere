package social.sphere;

import jakarta.servlet.http.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.*;
import org.springframework.messaging.simp.config.*;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.messaging.support.*;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;
import org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor;

@Configuration
@EnableWebSocketMessageBroker
class Sockets implements WebSocketMessageBrokerConfigurer, HttpSessionListener {
  private final ConcurrentHashMap<String, WebSocketSession> connections = new ConcurrentHashMap<>();

  @Override
  public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
    registration.addDecoratorFactory(
        handler ->
            new WebSocketHandlerDecorator(handler) {
              @Override
              public void afterConnectionEstablished(WebSocketSession socket) throws Exception {
                connections.put(socket.getId(), socket);
                super.afterConnectionEstablished(socket);
              }

              @Override
              public void afterConnectionClosed(WebSocketSession socket, CloseStatus status)
                  throws Exception {
                connections.remove(socket.getId());
                super.afterConnectionClosed(socket, status);
              }
            });
  }

  @Override
  public void sessionDestroyed(HttpSessionEvent event) {
    String id = event.getSession().getId();
    for (WebSocketSession socket : connections.values()) {
      if (id.equals(
          socket.getAttributes().get(HttpSessionHandshakeInterceptor.HTTP_SESSION_ID_ATTR_NAME))) {
        try {
          socket.close(CloseStatus.NORMAL);
        } catch (java.io.IOException ex) {
          org.slf4j.LoggerFactory.getLogger(Sockets.class).warn("Socket close failed", ex);
        }
      }
    }
  }

  public void registerStompEndpoints(StompEndpointRegistry endpoints) {
    endpoints
        .addEndpoint("/ws")
        .addInterceptors(new HttpSessionHandshakeInterceptor(java.util.List.of()));
  }

  public void configureMessageBroker(MessageBrokerRegistry broker) {
    broker.enableSimpleBroker("/queue");
    broker.setApplicationDestinationPrefixes("/app");
  }

  public void configureClientInboundChannel(ChannelRegistration inbound) {
    inbound.interceptors(
        new ChannelInterceptor() {
          public Message<?> preSend(Message<?> message, MessageChannel channel) {
            var h = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
            if (h == null || h.getCommand() == null) return message;
            String path = h.getDestination();
            boolean allowed =
                switch (h.getCommand()) {
                  case CONNECT, STOMP, DISCONNECT, UNSUBSCRIBE -> true;
                  case SEND -> "/app/chat".equals(path) || "/app/typing".equals(path);
                  case SUBSCRIBE -> "/user/queue/events".equals(path);
                  default -> false;
                };
            if (!allowed || h.getUser() == null)
              throw new MessageDeliveryException("Forbidden frame");
            return message;
          }
        });
  }
}

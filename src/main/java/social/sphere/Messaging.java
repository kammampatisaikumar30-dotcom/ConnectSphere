package social.sphere;

import static social.sphere.Errors.*;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.util.Map;
import org.springframework.messaging.handler.annotation.*;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.bind.annotation.*;

record Delivery(String handle, String type, Object payload) {}

@Component
class Push {
  private final SimpMessagingTemplate broker;

  Push(SimpMessagingTemplate broker) {
    this.broker = broker;
  }

  @TransactionalEventListener
  void deliver(Delivery event) {
    broker.convertAndSendToUser(
        event.handle(), "/queue/events", Map.of("type", event.type(), "data", event.payload()));
  }
}

@RestController
@Transactional
class Messaging {
  private final Network n;

  Messaging(Network n) {
    this.n = n;
  }

  record Send(@Positive long recipientId, @NotBlank @Size(max = 2000) String body) {}

  record Typing(@Positive long recipientId, boolean typing) {}

  Account sender(Principal principal) {
    return n.accounts.findByHandle(principal.getName()).orElseThrow(Errors::missing);
  }

  Account recipient(Account actor, long id) {
    Account to = n.account(id);
    check(!actor.id.equals(to.id));
    require(!to.followersOnly || n.follows.existsByMemberAndTarget(actor, to));
    return to;
  }

  Object view(Chat c) {
    return Map.of(
        "id",
        c.id,
        "sender",
        n.person(c.sender),
        "recipient",
        n.person(c.recipient),
        "body",
        c.body,
        "createdAt",
        c.createdAt);
  }

  @GetMapping("/api/messages")
  Object history(
      @RequestParam(required = false) Long peer, @RequestParam(defaultValue = "0") int page) {
    return n.chats.history(n.me(), peer, Network.page(page)).stream().map(this::view).toList();
  }

  @PostMapping("/api/messages")
  Object send(Principal principal, @Valid @RequestBody Send form) {
    Chat c = new Chat();
    c.sender = sender(principal);
    c.recipient = recipient(c.sender, form.recipientId);
    c.body = form.body.strip();
    n.chats.save(c);
    Object data = view(c);
    n.events.publishEvent(new Delivery(c.recipient.handle, "message", data));
    n.events.publishEvent(new Delivery(c.sender.handle, "message", data));
    return data;
  }

  @MessageMapping("/chat")
  void chat(Principal principal, @Valid @Payload Send form) {
    send(principal, form);
  }

  @MessageMapping("/typing")
  void typing(Principal principal, @Valid @Payload Typing form) {
    Account actor = sender(principal);
    Account to = recipient(actor, form.recipientId);
    if (!actor.hideStatus)
      n.events.publishEvent(
          new Delivery(to.handle, "typing", Map.of("senderId", actor.id, "typing", form.typing)));
  }

  @MessageExceptionHandler
  @SendToUser(value = "/queue/events", broadcast = false)
  Object error(Exception ex) {
    return Map.of("type", "error", "data", "Message rejected");
  }
}

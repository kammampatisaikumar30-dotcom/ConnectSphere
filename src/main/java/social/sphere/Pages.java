package social.sphere;

import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class Pages {
  @GetMapping("/")
  String index(Principal principal, Model model) {
    model.addAttribute("signedIn", principal != null);
    return "index";
  }
}

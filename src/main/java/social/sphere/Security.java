package social.sphere;

import java.util.Locale;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class Security {
  @Bean
  BCryptPasswordEncoder passwords() {
    return new BCryptPasswordEncoder(12);
  }

  @Bean
  UserDetailsService users(Accounts accounts) {
    return login -> {
      Account a =
          accounts
              .findByHandle(login.toLowerCase(Locale.ROOT))
              .orElseThrow(() -> new UsernameNotFoundException("Unknown account"));
      return User.withUsername(a.handle)
          .password(a.passwordHash)
          .roles(a.admin ? "ADMIN" : "USER")
          .build();
    };
  }

  @Bean
  SecurityFilterChain session(HttpSecurity http, Accounts accounts) throws Exception {
    return http.authorizeHttpRequests(
            a ->
                a.requestMatchers("/", "/assets/**", "/api/csrf", "/api/register", "/error")
                    .permitAll()
                    .requestMatchers("/api/admin/**")
                    .access((authentication, context) -> {
                      var principal = authentication.get();
                      boolean admin = principal.getAuthorities().stream()
                          .anyMatch(role -> "ROLE_ADMIN".equals(role.getAuthority()))
                          && accounts.findByHandle(principal.getName()).map(account -> account.admin).orElse(false);
                      return new org.springframework.security.authorization.AuthorizationDecision(admin);
                    })
                    .anyRequest()
                    .authenticated())
        .addFilterBefore(new AuthRateLimit(java.time.Clock.systemUTC(), 30),
            org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class)
        .headers(h -> h.contentSecurityPolicy(c -> c.policyDirectives(
            "default-src 'self'; frame-ancestors 'none'; object-src 'none'; "
            + "base-uri 'none'; form-action 'self'; img-src 'self' blob:; "
            + "style-src 'self' 'unsafe-inline'; script-src 'self'")))
        .exceptionHandling(e -> e.authenticationEntryPoint((q, r, x) -> r.setStatus(401)))
        .formLogin(
            f ->
                f.loginPage("/api/login")
                    .loginProcessingUrl("/api/login")
                    .successHandler((q, r, a) -> r.setStatus(204))
                    .failureHandler((q, r, x) -> r.setStatus(401))
                    .permitAll())
        .logout(l -> l.logoutUrl("/api/logout").logoutSuccessHandler((q, r, a) -> r.setStatus(204)))
        .build();
  }
}

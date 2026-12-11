package com.example.interview.room;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
public class AuthController {
    private final IdentityService identity;
    private final AccountService accounts;
    private final CatalogService catalog;
    private final AuthenticationManager authentication;
    private final SessionAuthenticationStrategy sessions;
    private final SecurityContextRepository contexts;
    public AuthController(IdentityService identity, AccountService accounts, CatalogService catalog,
            AuthenticationManager authentication, SessionAuthenticationStrategy sessions, SecurityContextRepository contexts) {
        this.identity = identity; this.accounts = accounts; this.catalog = catalog;
        this.authentication = authentication; this.sessions = sessions; this.contexts = contexts;
    }
    @GetMapping("/api/bootstrap")
    Api.Bootstrap bootstrap(HttpServletRequest request, CsrfToken token) {
        Actor actor = identity.actor(request);
        return new Api.Bootstrap(accounts.user(actor), new Api.CsrfView(token.getToken(), token.getHeaderName(), token.getParameterName()),
                !actor.account(), catalog.version());
    }
    @PostMapping("/api/auth/register")
    ResponseEntity<Api.UserView> register(@Valid @RequestBody Api.RegisterRequest body, HttpServletRequest request, HttpServletResponse response) {
        Api.UserView user = accounts.register(body, identity.actor(request));
        RoomPrincipal principal = new RoomPrincipal(user.id(), null, 0);
        establish(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()), request, response);
        return ResponseEntity.status(HttpStatus.CREATED).body(user);
    }
    @PostMapping(value = "/api/auth/login", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    Map<String, Boolean> login(@RequestParam String username, @RequestParam String password,
            HttpServletRequest request, HttpServletResponse response) {
        if (username.isBlank() || username.length() > 254 || password.isEmpty() || password.length() > 128) throw badCredentials();
        Actor before = identity.actor(request);
        Authentication auth;
        try { auth = authentication.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(username, password)); }
        catch (AuthenticationException ex) { throw badCredentials(); }
        RoomPrincipal principal = (RoomPrincipal) auth.getPrincipal();
        identity.adoptGuest(before, principal.accountId(), principal.credentialRevision());
        establish(auth, request, response);
        return Map.of("ok", true);
    }
    private void establish(Authentication auth, HttpServletRequest request, HttpServletResponse response) {
        sessions.onAuthentication(auth, request, response);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth); SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
    }
    private ApiException badCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "이메일 또는 비밀번호를 확인해 주세요.");
    }
}

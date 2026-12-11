package com.example.interview.room;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/account")
public class AccountController {
    private final IdentityService identity;
    private final AccountService accounts;
    private final PracticeService practice;
    private final JdbcIndexedSessionRepository httpSessions;
    private final SecurityContextRepository securityContexts;
    public AccountController(IdentityService identity, AccountService accounts, PracticeService practice,
                             JdbcIndexedSessionRepository httpSessions, SecurityContextRepository securityContexts) {
        this.identity = identity; this.accounts = accounts; this.practice = practice; this.httpSessions = httpSessions;
        this.securityContexts = securityContexts;
    }
    @PutMapping
    Api.UserView update(@Valid @RequestBody Api.AccountRequest body, HttpServletRequest request) {
        return accounts.update(identity.actor(request), body);
    }
    @PostMapping("/password")
    Map<String, Boolean> password(@Valid @RequestBody Api.PasswordRequest body, HttpServletRequest request, HttpServletResponse response) {
        Actor actor = identity.actor(request);
        long revision = accounts.password(actor, body);
        // Capture the new credential epoch only for the browser that changed the password.
        // A delayed login validated against the old hash keeps its old epoch and is rejected by actor().
        RoomPrincipal principal = new RoomPrincipal(actor.accountId(), null, revision);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(context);
        securityContexts.saveContext(context, request, response);
        // Revoke other browsers while allowing the current settings form to retain its CSRF token.
        String current = request.getSession().getId();
        httpSessions.findByPrincipalName(actor.accountId()).keySet().stream().filter(id -> !id.equals(current)).forEach(httpSessions::deleteById);
        return Map.of("ok", true);
    }
    @GetMapping("/export")
    ResponseEntity<?> export(HttpServletRequest request) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"question-practice-export.json\"")
            .contentType(MediaType.APPLICATION_JSON).body(practice.export(identity.actor(request)));
    }
    @DeleteMapping
    Map<String, Boolean> delete(@Valid @RequestBody Api.DeleteAccountRequest body,
            HttpServletRequest request, HttpServletResponse response) {
        Actor actor = identity.actor(request);
        accounts.delete(actor, body.password());
        httpSessions.findByPrincipalName(actor.accountId()).keySet().forEach(httpSessions::deleteById);
        new SecurityContextLogoutHandler().logout(request, response, null);
        return Map.of("ok", true);
    }
}

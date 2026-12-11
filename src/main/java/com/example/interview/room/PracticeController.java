package com.example.interview.room;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class PracticeController {
    private final IdentityService identity;
    private final PracticeService practice;
    public PracticeController(IdentityService identity, PracticeService practice) { this.identity = identity; this.practice = practice; }
    @PostMapping("/api/practice-sessions")
    ResponseEntity<Api.SessionView> create(@Valid @RequestBody Api.CreateSessionRequest body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(practice.create(identity.actor(request), body));
    }
    @GetMapping("/api/practice-sessions/{id}")
    Api.SessionView get(@PathVariable String id, HttpServletRequest request) { return practice.get(identity.actor(request), id); }
    @PutMapping("/api/practice-sessions/{id}/answers/{answerId}")
    Api.AnswerView answer(@PathVariable String id, @PathVariable String answerId, @Valid @RequestBody Api.AnswerRequest body,
                         HttpServletRequest request) {
        return practice.answer(identity.actor(request), id, answerId, body);
    }
    @PostMapping("/api/practice-sessions/{id}/complete")
    Api.SessionView complete(@PathVariable String id, HttpServletRequest request) { return practice.complete(identity.actor(request), id); }
    @PostMapping("/api/practice-sessions/{id}/abandon")
    Api.SessionView abandon(@PathVariable String id, HttpServletRequest request) { return practice.abandon(identity.actor(request), id); }
    @GetMapping("/api/history")
    Api.PageView<Api.SessionSummary> history(HttpServletRequest request,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "all") String status, @RequestParam(defaultValue = "all") String job) {
        return practice.history(identity.actor(request), status, job, page, size);
    }
    @DeleteMapping("/api/history/{id}")
    Map<String, Boolean> delete(@PathVariable String id, HttpServletRequest request) {
        practice.delete(identity.actor(request), id); return Map.of("ok", true);
    }
    @GetMapping("/api/dashboard")
    Api.Dashboard dashboard(HttpServletRequest request) { return practice.dashboard(identity.actor(request)); }
}

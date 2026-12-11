package com.example.interview.room;

import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataAccessException;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

@Controller
public class PageController {
    private final JdbcTemplate jdbc;
    private volatile boolean applicationReady;
    public PageController(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @EventListener(ApplicationReadyEvent.class)
    void ready() { applicationReady = true; }
    @GetMapping({"/", "/questions", "/review", "/practice/{id}", "/history", "/history/{id}", "/login", "/signup", "/settings"})
    String app() { return "app"; }
    @GetMapping({"/add-question", "/Question/add"})
    String addQuestion() { return "redirect:/questions?new=1"; }
    @PostMapping({"/start-interview", "/start-question"})
    String oldPractice() { return "redirect:/"; }
    @GetMapping("/health") @ResponseBody
    ResponseEntity<Map<String, String>> health() {
        if (!applicationReady) return ResponseEntity.status(503).body(Map.of("status", "STARTING"));
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            return ResponseEntity.ok(Map.of("status", "UP"));
        } catch (DataAccessException ex) {
            return ResponseEntity.status(503).body(Map.of("status", "DOWN"));
        }
    }
    @GetMapping("/health/live") @ResponseBody
    Map<String, String> live() { return Map.of("status", "UP"); }
}

package com.example.interview.room;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class QuestionController {
    private final IdentityService identity;
    private final CatalogService catalog;
    private final QuestionService questions;
    public QuestionController(IdentityService identity, CatalogService catalog, QuestionService questions) {
        this.identity = identity; this.catalog = catalog; this.questions = questions;
    }
    @GetMapping("/api/catalog") Api.Catalog catalog() { return catalog.catalog(); }
    @GetMapping("/api/questions")
    Api.PageView<Api.QuestionView> list(HttpServletRequest request,
            @RequestParam(defaultValue = "all") String job, @RequestParam(defaultValue = "all") String type,
            @RequestParam(defaultValue = "all") String difficulty, @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "false") boolean bookmarked, @RequestParam(defaultValue = "false") boolean mine,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size) {
        return questions.list(identity.actor(request), job, type, difficulty, q, bookmarked, mine, page, size);
    }
    @GetMapping("/api/questions/{id}")
    Api.QuestionView get(@PathVariable String id, HttpServletRequest request) { return questions.get(identity.actor(request), id); }
    @PostMapping("/api/questions")
    ResponseEntity<Api.QuestionView> create(@Valid @RequestBody Api.QuestionRequest body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(questions.create(identity.actor(request), body));
    }
    @PutMapping("/api/questions/{id}")
    Api.QuestionView update(@PathVariable String id, @Valid @RequestBody Api.QuestionRequest body, HttpServletRequest request) {
        return questions.update(identity.actor(request), id, body);
    }
    @DeleteMapping("/api/questions/{id}")
    Map<String, Boolean> delete(@PathVariable String id, @RequestParam long version, HttpServletRequest request) {
        questions.delete(identity.actor(request), id, version); return Map.of("ok", true);
    }
    @PostMapping("/api/bookmarks/{id}")
    Map<String, Boolean> bookmark(@PathVariable String id, HttpServletRequest request) {
        return Map.of("bookmarked", questions.bookmark(identity.actor(request), id, true));
    }
    @DeleteMapping("/api/bookmarks/{id}")
    Map<String, Boolean> removeBookmark(@PathVariable String id, HttpServletRequest request) {
        return Map.of("bookmarked", questions.bookmark(identity.actor(request), id, false));
    }
}

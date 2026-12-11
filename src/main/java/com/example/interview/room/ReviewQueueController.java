package com.example.interview.room;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

@RestController
public class ReviewQueueController {
    private final IdentityService identity;
    private final ReviewQueueService review;
    public ReviewQueueController(IdentityService identity, ReviewQueueService review) {
        this.identity = identity; this.review = review;
    }
    @GetMapping("/api/review-queue")
    Api.PageView<Api.ReviewQueueItem> list(HttpServletRequest request,
            @RequestParam(defaultValue = "all") String job, @RequestParam(defaultValue = "all") String type,
            @RequestParam(defaultValue = "all") String difficulty, @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size) {
        return review.list(identity.actor(request), job, type, difficulty, q, page, size);
    }
}

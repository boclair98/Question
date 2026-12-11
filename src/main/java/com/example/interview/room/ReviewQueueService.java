package com.example.interview.room;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewQueueService {
    private final ReviewQuery review;
    private final QuestionService questions;
    private final QuestionRepository questionRepository;
    private final CatalogService catalog;
    private final ObjectMapper json;
    private final RecordingStore recordings;
    public ReviewQueueService(ReviewQuery review, QuestionService questions, QuestionRepository questionRepository,
                              CatalogService catalog, ObjectMapper json, RecordingStore recordings) {
        this.review = review; this.questions = questions; this.questionRepository = questionRepository;
        this.catalog = catalog; this.json = json;
        this.recordings = recordings;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Api.PageView<Api.ReviewQueueItem> list(Actor actor, String job, String type, String difficulty,
                                                String text, int page, int size) {
        Rules.page(page, size);
        String jobId = catalog.filterJob(job);
        Rules.choice("type", type, "all", "technical", "personality");
        Rules.choice("difficulty", difficulty, "all", "basic", "intermediate", "advanced");
        String search = Rules.search(text);
        var visible = questions.pool(actor, jobId, type, difficulty, search, false, false);
        long count = questionRepository.count(visible.and(review.eligible(actor)));
        var rows = review.page(actor, visible, page, size);
        var audioStates = recordings.states(rows.stream().map(row -> row.answerId()).toList());
        Set<String> bookmarked = questions.bookmarkedIds(actor);
        Map<String, Api.JobView> jobs = rows.isEmpty() ? Map.of() : catalog.catalog().jobs().stream()
                .collect(Collectors.toMap(Api.JobView::id, value -> value));
        var items = rows.stream().map(row -> {
            Api.JobView previousJob = jobs.get(row.jobId());
            if (previousJob == null) throw new IllegalStateException("Review session job is missing");
            return new Api.ReviewQueueItem(questions.view(row.question(), bookmarked, actor), row.answerText(),
                    previousPrompt(row.questionSnapshot()), "again", row.completedAt(), row.sessionId(), row.answerId(), previousJob,
                    audioStates.getOrDefault(row.answerId(), RecordingStore.EMPTY).clip());
        }).toList();
        return new Api.PageView<>(items, page, size, count, (int) ((count + size - 1) / size));
    }

    private String previousPrompt(String snapshot) {
        try { return json.readValue(snapshot, Api.QuestionView.class).prompt(); }
        catch (Exception ex) { throw new IllegalStateException("Cannot read prior review question snapshot", ex); }
    }
}

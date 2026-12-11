package com.example.interview.room;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PracticeService {
    private static final ZoneId STATS_ZONE = ZoneId.of("Asia/Seoul");
    private static final Sort RECENT = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    private final PracticeSessionRepository sessions;
    private final QuestionService questions;
    private final BookmarkRepository bookmarks;
    private final CatalogService catalog;
    private final IdentityService identity;
    private final SessionMetrics metrics;
    private final ObjectMapper json;
    private final QuestionRepository questionRepository;
    private final Clock clock;
    private final RecordingStore recordings;
    public PracticeService(PracticeSessionRepository sessions, QuestionService questions, BookmarkRepository bookmarks,
            CatalogService catalog, IdentityService identity, SessionMetrics metrics, ObjectMapper json, Clock clock,
            QuestionRepository questionRepository, RecordingStore recordings) {
        this.sessions = sessions; this.questions = questions; this.bookmarks = bookmarks; this.catalog = catalog;
        this.identity = identity; this.metrics = metrics; this.json = json; this.clock = clock;
        this.questionRepository = questionRepository;
        this.recordings = recordings;
    }
    static Specification<PracticeSession> owned(Actor actor) {
        return (root, query, cb) -> ownerScope(root.get("owner"), cb, actor);
    }
    static jakarta.persistence.criteria.Predicate ownerScope(jakarta.persistence.criteria.Path<?> owner,
            jakarta.persistence.criteria.CriteriaBuilder cb, Actor actor) {
        return actor.account() ? cb.equal(owner.get("accountId"), actor.accountId())
            : cb.and(cb.equal(owner.get("id"), actor.ownerId()), cb.isNull(owner.get("accountId")));
    }
    private boolean owns(PracticeSession session, Actor actor) {
        return actor.account() ? Objects.equals(session.owner.accountId, actor.accountId())
            : Objects.equals(session.owner.id, actor.ownerId()) && session.owner.accountId == null;
    }
    private PracticeSession session(Actor actor, String id, boolean lock) {
        PracticeSession session = (lock ? sessions.lockById(id) : sessions.findById(id)).orElseThrow(ApiException::notFound);
        session.owner = (PracticeOwner) org.hibernate.Hibernate.unproxy(session.owner);
        if (!owns(session, actor)) throw ApiException.notFound();
        return session;
    }

    @Transactional
    public Api.SessionView create(Actor actor, Api.CreateSessionRequest request) {
        JobRole job = catalog.job(request.jobId());
        String type = Rules.choice("type", request.type(), "mixed", "technical", "personality");
        String difficulty = Rules.choice("difficulty", request.difficulty(), "all", "basic", "intermediate", "advanced");
        String mode = Rules.choice("mode", request.mode(), "timed", "free");
        String source = Rules.choice("source", request.source(), "all", "bookmarks", "mine", "review", "selected");
        List<String> selectedIds = request.questionIds();
        int count;
        if (source.equals("selected")) {
            if (selectedIds == null || selectedIds.isEmpty() || selectedIds.size() > 10
                    || new HashSet<>(selectedIds).size() != selectedIds.size())
                throw ApiException.invalid("questionIds", "중복 없는 질문을 1~10개 선택해 주세요.");
            count = request.questionCount();
            if (count != selectedIds.size()) throw ApiException.invalid("questionCount", "선택한 질문 수와 요청 문항 수가 같아야 합니다.");
        } else {
            if (selectedIds != null) throw ApiException.invalid("questionIds", "질문 ID는 selected 방식에서만 보낼 수 있습니다.");
            count = Rules.choice("questionCount", request.questionCount(), 3, 5, 10);
        }
        int readSeconds = Rules.choice("readSeconds", request.readSeconds(), 0, 10, 20);
        int answerSeconds = Rules.choice("answerSeconds", request.answerSeconds(), 30, 60, 90, 120);
        if (source.equals("bookmarks") || source.equals("mine")) actor.requireAccount();
        String requestId = UUID.fromString(request.requestId()).toString();
        // Keep legacy fingerprints unchanged for pre-V3 requests; selected IDs are ordered, not a set.
        String fingerprint = source.equals("selected")
                ? fingerprint(job.id, type, difficulty, mode, source, count, readSeconds, answerSeconds, selectedIds)
                : fingerprint(job.id, type, difficulty, mode, source, count, readSeconds, answerSeconds);
        // All creation requests by an account serialize on its primary owner row; guests use their own row.
        PracticeOwner owner = identity.lockOwner(actor);
        // Adoption can unite arbitrarily many owner rows. Check the entire actor/request scope,
        // rather than a page whose most recent matching payloads could conceal an older conflict.
        var existingRequest = owned(actor).and((root, query, cb) -> cb.equal(root.get("requestId"), requestId));
        if (sessions.exists(existingRequest.and((root, query, cb) -> cb.notEqual(root.get("requestFingerprint"), fingerprint))))
            throw new ApiException(HttpStatus.CONFLICT, "REQUEST_ID_CONFLICT", "같은 요청 번호로 다른 설정을 보낼 수 없습니다.");
        var existing = sessions.findAll(existingRequest.and((root, query, cb) -> cb.equal(root.get("requestFingerprint"), fingerprint)),
                PageRequest.of(0, 1, RECENT)).getContent();
        // If several pre-adoption owners used an identical request, choose createdAt DESC, id DESC.
        if (!existing.isEmpty()) return view(existing.get(0), actor);
        List<PracticeQuestion> selected = source.equals("selected")
                ? questions.selected(actor, selectedIds, job.id, type, difficulty)
                : questions.random(actor, job.id, type, difficulty, source, count);
        if (selected.isEmpty()) throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "EMPTY_POOL", "조건에 맞는 질문이 없습니다. 직무나 유형을 바꿔 주세요.");
        PracticeSession session = new PracticeSession();
        session.id = UUID.randomUUID().toString(); session.owner = owner; session.requestId = requestId;
        session.requestFingerprint = fingerprint; session.jobId = job.id; session.jobName = job.name;
        session.type = type; session.difficulty = difficulty; session.mode = mode; session.readSeconds = readSeconds;
        session.answerSeconds = answerSeconds; session.requestedCount = count; session.questionCount = selected.size();
        session.status = "active"; session.createdAt = clock.instant(); session.updatedAt = session.createdAt;
        Set<String> bookmarked = questions.bookmarkedIds(actor);
        for (int index = 0; index < selected.size(); index++) {
            PracticeQuestion question = selected.get(index);
            PracticeAnswer answer = new PracticeAnswer();
            answer.id = UUID.randomUUID().toString(); answer.session = session; answer.positionIndex = index;
            answer.questionId = question.id; answer.questionSnapshot = encode(questions.view(question, bookmarked, actor));
            answer.answerText = ""; answer.selfRating = "unrated"; answer.elapsedSeconds = 0; answer.status = "draft";
            session.answers.add(answer);
        }
        session = sessions.saveAndFlush(session);
        return view(session, actor);
    }

    @Transactional(readOnly = true)
    public Api.SessionView get(Actor actor, String id) { return view(session(actor, id, false), actor); }

    @Transactional
    public Api.AnswerView answer(Actor actor, String id, String answerId, Api.AnswerRequest request) {
        Rules.choice("selfRating", request.selfRating(), "unrated", "again", "okay", "confident");
        Rules.choice("status", request.status(), "draft", "answered", "skipped");
        // The same parent lock is used by save, complete, abandon and delete.
        PracticeSession session = session(actor, id, true);
        active(session);
        PracticeAnswer answer = findAnswer(session, answerId);
        Set<String> bookmarked = questions.bookmarkedIds(actor);
        Set<String> available = questions.accessibleIds(actor, List.of(answer.questionId));
        if (request.version() != answer.version) throw ApiException.conflict(answerView(answer, bookmarked, available));
        answer.answerText = request.answerText(); answer.selfRating = request.selfRating();
        answer.elapsedSeconds = request.elapsedSeconds(); answer.status = request.status();
        recount(session); session.updatedAt = clock.instant(); sessions.flush();
        return answerView(answer, bookmarked, available);
    }

    @Transactional
    public Api.RecordingState saveRecording(Actor actor, String id, String answerId, long revision, Api.RecordingClip clip, byte[] bytes) {
        // Serialize quota checks across all sessions of the same account or guest.
        identity.lockOwner(actor);
        PracticeSession session = session(actor, id, true);
        findAnswer(session, answerId);
        Api.RecordingState current = recordings.state(answerId);
        if (current.clip() != null && current.clip().id().equals(clip.id())) {
            boolean samePayload = clip.equals(current.clip())
                    && recordings.audio(answerId, clip.id()).filter(audio -> Arrays.equals(audio.bytes(), bytes)).isPresent();
            if (samePayload) return current;
            throw new ApiException(HttpStatus.CONFLICT, "RECORDING_ID_CONFLICT", "이 녹음의 저장 요청이 이미 처리됐어요.");
        }
        active(session);
        if (revision != current.revision()) throw recordingConflict(current);
        int increase = clip.byteCount() - (current.clip() == null ? 0 : current.clip().byteCount());
        if (increase > 0 && recordings.bytesUsed(actor) + increase > RecordingStore.OWNER_CAPACITY) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "RECORDING_QUOTA",
                    "녹음 보관 공간이 가득 찼어요. 기록에서 오래된 녹음을 지운 뒤 다시 저장해 주세요.");
        }
        return recordings.save(answerId, current, clip, bytes);
    }

    @Transactional(readOnly = true)
    public RecordingStore.Audio recording(Actor actor, String id, String answerId, String clipId) {
        findAnswer(session(actor, id, false), answerId);
        return recordings.audio(answerId, clipId).orElseThrow(ApiException::notFound);
    }

    @Transactional
    public Api.RecordingState removeRecording(Actor actor, String id, String answerId, String clipId) {
        findAnswer(session(actor, id, true), answerId);
        Api.RecordingState current = recordings.state(answerId);
        if (current.clip() == null) return current;
        if (!current.clip().id().equals(clipId)) throw recordingConflict(current);
        // Owners may remove their audio even after completing the written answer.
        return recordings.remove(answerId, current);
    }

    private static PracticeAnswer findAnswer(PracticeSession session, String answerId) {
        return session.answers.stream().filter(item -> item.id.equals(answerId)).findFirst().orElseThrow(ApiException::notFound);
    }

    private static ApiException recordingConflict(Api.RecordingState current) {
        return new ApiException(HttpStatus.CONFLICT, "RECORDING_CHANGED",
                "다른 화면에서 녹음이 변경됐어요. 저장된 녹음을 확인해 주세요.", null, current);
    }
    @Transactional
    public Api.SessionView complete(Actor actor, String id) {
        PracticeSession session = session(actor, id, true);
        if (session.status.equals("completed")) return view(session, actor);
        active(session);
        if (session.answers.stream().anyMatch(item -> item.status.equals("draft")))
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INCOMPLETE", "모든 질문을 답변 완료 또는 건너뛰기로 표시해 주세요.");
        recount(session); session.status = "completed"; session.completedAt = clock.instant(); session.updatedAt = session.completedAt;
        sessions.flush();
        return view(session, actor);
    }
    @Transactional
    public Api.SessionView abandon(Actor actor, String id) {
        PracticeSession session = session(actor, id, true);
        if (session.status.equals("abandoned")) return view(session, actor);
        active(session); session.status = "abandoned"; session.updatedAt = clock.instant();
        sessions.flush(); return view(session, actor);
    }
    private void active(PracticeSession session) {
        if (!session.status.equals("active")) throw new ApiException(HttpStatus.CONFLICT, "SESSION_CLOSED", "완료하거나 중단한 연습은 수정할 수 없습니다.");
    }
    private void recount(PracticeSession session) {
        session.answeredCount = (int) session.answers.stream().filter(item -> item.status.equals("answered")).count();
        session.skippedCount = (int) session.answers.stream().filter(item -> item.status.equals("skipped")).count();
        session.practiceSeconds = session.answers.stream().mapToLong(item -> item.elapsedSeconds).sum();
    }
    @Transactional(readOnly = true)
    public Api.PageView<Api.SessionSummary> history(Actor actor, String status, String job, int page, int size) {
        Rules.page(page, size);
        Rules.choice("status", status, "all", "active", "completed", "abandoned");
        String jobId = catalog.filterJob(job);
        Specification<PracticeSession> filter = owned(actor);
        if (!status.equals("all")) filter = filter.and((root, query, cb) -> cb.equal(root.get("status"), status));
        if (jobId != null) filter = filter.and((root, query, cb) -> cb.equal(root.get("jobId"), jobId));
        var data = sessions.findAll(filter, PageRequest.of(page, size, RECENT));
        return new Api.PageView<>(data.getContent().stream().map(item -> summary(item, actor)).toList(),
                page, size, data.getTotalElements(), data.getTotalPages());
    }
    @Transactional
    public void delete(Actor actor, String id) {
        PracticeSession session = session(actor, id, true);
        sessions.delete(session); sessions.flush();
    }
    @Transactional(readOnly = true)
    public Api.Dashboard dashboard(Actor actor) {
        SessionMetrics.Totals totals = metrics.totals(actor, null, null);
        List<Api.DayStats> weekly = new ArrayList<>();
        if (totals.completed() > 0) {
            LocalDate today = LocalDate.now(clock.withZone(STATS_ZONE));
            for (int days = 6; days >= 0; days--) {
                LocalDate day = today.minusDays(days);
                var value = metrics.totals(actor, day.atStartOfDay(STATS_ZONE).toInstant(), day.plusDays(1).atStartOfDay(STATS_ZONE).toInstant());
                weekly.add(new Api.DayStats(day, value.completed(), value.answered(), value.seconds()));
            }
        }
        List<Api.SessionSummary> recent = sessions.findAll(owned(actor), PageRequest.of(0, 5, RECENT)).getContent()
                .stream().map(item -> summary(item, actor)).toList();
        Api.SessionSummary active = sessions.findAll(owned(actor).and((root, query, cb) -> cb.equal(root.get("status"), "active")),
                PageRequest.of(0, 1, RECENT)).getContent().stream().findFirst().map(item -> summary(item, actor)).orElse(null);
        return new Api.Dashboard(totals.completed(), totals.answered(), totals.seconds(),
                actor.account() ? bookmarks.countByAccountId(actor.accountId()) : 0, totals.last(), recent, weekly, metrics.byJob(actor), active,
                questions.reviewCount(actor));
    }
    Api.SessionSummary summary(PracticeSession session, Actor actor) {
        return new Api.SessionSummary(session.id, new Api.SessionJob(session.jobId, session.jobName), session.type, session.difficulty,
            session.mode, session.readSeconds, session.answerSeconds, session.requestedCount, session.questionCount,
            session.answeredCount, session.skippedCount, session.status, session.createdAt, session.completedAt,
            session.version, actor.account() ? "account" : "guest");
    }
    Api.SessionView view(PracticeSession session, Actor actor) {
        Set<String> bookmarked = questions.bookmarkedIds(actor);
        Set<String> available = questions.accessibleIds(actor, session.answers.stream().map(answer -> answer.questionId).toList());
        return new Api.SessionView(session.id, new Api.SessionJob(session.jobId, session.jobName), session.type, session.difficulty,
            session.mode, session.readSeconds, session.answerSeconds, session.requestedCount, session.questionCount,
            session.answeredCount, session.skippedCount, session.status, session.createdAt, session.completedAt,
            session.answers.stream().map(item -> answerView(item, bookmarked, available)).toList(), session.version,
            actor.account() ? "account" : "guest", recordings.states(session.answers.stream().map(item -> item.id).toList()));
    }
    private Api.AnswerView answerView(PracticeAnswer answer, Set<String> bookmarked, Set<String> available) {
        Api.QuestionView snapshot;
        try { snapshot = json.readValue(answer.questionSnapshot, Api.QuestionView.class); }
        catch (Exception ex) { throw new IllegalStateException("Cannot read question snapshot", ex); }
        Api.QuestionView question = new Api.QuestionView(snapshot.id(), snapshot.jobId(), snapshot.type(), snapshot.difficulty(),
            snapshot.prompt(), snapshot.intent(), snapshot.answerGuide(), snapshot.followUps(), snapshot.tags(), snapshot.source(),
            bookmarked.contains(snapshot.id()), snapshot.owned(), snapshot.version(), snapshot.createdAt());
        return new Api.AnswerView(answer.id, answer.positionIndex, question, answer.answerText, answer.selfRating,
            answer.elapsedSeconds, answer.status, answer.version, available.contains(answer.questionId));
    }
    private String encode(Object value) {
        try { return json.writeValueAsString(value); }
        catch (Exception ex) { throw new IllegalStateException("Cannot encode snapshot", ex); }
    }
    private String fingerprint(Object... values) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(encode(values).getBytes(StandardCharsets.UTF_8))); }
        catch (Exception ex) { throw new IllegalStateException("Cannot fingerprint request", ex); }
    }
    @Transactional(readOnly = true)
    public Map<String, Object> export(Actor actor) {
        actor.requireAccount();
        Set<String> bookmarked = questions.bookmarkedIds(actor);
        return Map.of("exportedAt", clock.instant(), "user", IdentityService.view(identity.account(actor)),
            "questions", questionRepository.findByOwnerIdOrderByCreatedAtAsc(actor.accountId()).stream().map(item -> questions.view(item, bookmarked, actor)).toList(),
            "bookmarks", bookmarked.stream().sorted().toList(),
            "sessions", sessions.findAll(owned(actor), RECENT).stream().map(item -> view(item, actor)).toList());
    }
}

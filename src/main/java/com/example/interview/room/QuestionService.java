package com.example.interview.room;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.util.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QuestionService {
    private final QuestionRepository questions;
    private final BookmarkRepository bookmarks;
    private final CatalogService catalog;
    private final IdentityService identity;
    private final EntityManager em;
    private final Clock clock;
    private final ReviewQuery review;
    public QuestionService(QuestionRepository questions, BookmarkRepository bookmarks, CatalogService catalog,
                           IdentityService identity, EntityManager em, Clock clock, ReviewQuery review) {
        this.questions = questions; this.bookmarks = bookmarks; this.catalog = catalog;
        this.identity = identity; this.em = em; this.clock = clock; this.review = review;
    }
    @Transactional(readOnly = true)
    public Api.PageView<Api.QuestionView> list(Actor actor, String job, String type, String difficulty,
                                               String text, boolean bookmarked, boolean mine, int page, int size) {
        Rules.page(page, size);
        String jobId = catalog.filterJob(job);
        Rules.choice("type", type, "all", "technical", "personality");
        Rules.choice("difficulty", difficulty, "all", "basic", "intermediate", "advanced");
        String q = Rules.search(text);
        if (bookmarked || mine) actor.requireAccount();
        var data = questions.findAll(pool(actor, jobId, type, difficulty, q, bookmarked, mine),
                                     PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"))));
        Set<String> ids = bookmarkedIds(actor);
        return new Api.PageView<>(data.getContent().stream().map(item -> view(item, ids, actor)).toList(),
                                  page, size, data.getTotalElements(), data.getTotalPages());
    }
    @Transactional(readOnly = true)
    public Api.QuestionView get(Actor actor, String id) { return view(accessible(actor, id), bookmarkedIds(actor), actor); }

    PracticeQuestion accessible(Actor actor, String id) {
        PracticeQuestion question = questions.findById(id).orElseThrow(ApiException::notFound);
        if (!visible(actor, question)) throw ApiException.notFound();
        return question;
    }
    private boolean visible(Actor actor, PracticeQuestion question) {
        return "curated".equals(question.source) || (actor.account() && Objects.equals(question.ownerId, actor.accountId()));
    }
    Set<String> accessibleIds(Actor actor, Collection<String> ids) {
        if (ids.isEmpty()) return Set.of();
        Set<String> result = new HashSet<>();
        questions.findAllById(new HashSet<>(ids)).stream().filter(question -> visible(actor, question)).forEach(question -> result.add(question.id));
        return result;
    }
    List<PracticeQuestion> selected(Actor actor, List<String> ids, String jobId, String type, String difficulty) {
        Map<String, PracticeQuestion> found = new HashMap<>();
        questions.findAllById(ids).forEach(question -> found.put(question.id, question));
        if (found.size() != ids.size() || found.values().stream().anyMatch(question -> !visible(actor, question)))
            throw ApiException.notFound();
        List<PracticeQuestion> ordered = ids.stream().map(found::get).toList();
        boolean mismatch = ordered.stream().anyMatch(question ->
                (question.jobId != null && !question.jobId.equals(jobId))
                || (!type.equals("mixed") && !type.equals(question.type))
                || (!difficulty.equals("all") && !difficulty.equals(question.difficulty)));
        if (mismatch) throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "QUESTION_FILTER_MISMATCH",
                "선택한 질문의 직무·유형·난이도와 연습 설정이 맞지 않습니다.",
                Map.of("questionIds", "같은 직무와 공통 질문을 선택하거나 연습 설정을 변경해 주세요."), null);
        return ordered;
    }
    @Transactional(readOnly = true)
    public long reviewCount(Actor actor) {
        return questions.count(pool(actor, null, "all", "all", "", false, false).and(review.eligible(actor)));
    }
    private PracticeQuestion owned(Actor actor, String id) {
        actor.requireAccount();
        PracticeQuestion question = questions.lockById(id).orElseThrow(ApiException::notFound);
        if (!"personal".equals(question.source) || !Objects.equals(question.ownerId, actor.accountId())) throw ApiException.notFound();
        return question;
    }
    @Transactional
    public Api.QuestionView create(Actor actor, Api.QuestionRequest request) {
        actor.requireAccount(); identity.lockOwner(actor);
        PracticeQuestion question = new PracticeQuestion();
        question.id = UUID.randomUUID().toString(); question.ownerId = actor.accountId();
        question.source = "personal"; question.createdAt = clock.instant();
        apply(question, request);
        question = questions.saveAndFlush(question);
        return view(question, bookmarkedIds(actor), actor);
    }
    @Transactional
    public Api.QuestionView update(Actor actor, String id, Api.QuestionRequest request) {
        actor.requireAccount(); identity.lockOwner(actor);
        PracticeQuestion question = owned(actor, id);
        if (request.version() == null) throw ApiException.invalid("version", "현재 질문의 버전이 필요합니다.");
        if (request.version() != question.version) throw ApiException.conflict(view(question, bookmarkedIds(actor), actor));
        apply(question, request); questions.flush();
        return view(question, bookmarkedIds(actor), actor);
    }
    @Transactional
    public void delete(Actor actor, String id, long version) {
        actor.requireAccount(); identity.lockOwner(actor);
        if (version < 0) throw ApiException.invalid("version", "현재 질문의 버전이 필요합니다.");
        PracticeQuestion question = owned(actor, id);
        if (version != question.version) throw ApiException.conflict(view(question, bookmarkedIds(actor), actor));
        questions.delete(question); questions.flush();
    }
    private void apply(PracticeQuestion question, Api.QuestionRequest request) {
        question.jobId = request.jobId() == null || request.jobId().isBlank() ? null : catalog.job(request.jobId()).id;
        question.type = Rules.choice("type", request.type(), "technical", "personality");
        question.difficulty = Rules.choice("difficulty", request.difficulty(), "basic", "intermediate", "advanced");
        question.prompt = request.prompt().strip();
        if (question.prompt.length() < 10) throw ApiException.invalid("prompt", "질문은 10자 이상으로 입력해 주세요.");
        question.intent = request.intent() == null ? "" : request.intent().strip();
        question.answerGuide = Rules.list(request.answerGuide());
        question.followUps = Rules.list(request.followUps());
        question.tags = Rules.list(request.tags());
    }
    @Transactional
    public boolean bookmark(Actor actor, String questionId, boolean enabled) {
        actor.requireAccount(); identity.lockOwner(actor);
        accessible(actor, questionId);
        if (enabled && !bookmarks.existsByAccountIdAndQuestionId(actor.accountId(), questionId)) {
            QuestionBookmark bookmark = new QuestionBookmark();
            bookmark.id = UUID.randomUUID().toString(); bookmark.accountId = actor.accountId();
            bookmark.questionId = questionId; bookmark.createdAt = clock.instant();
            bookmarks.saveAndFlush(bookmark);
        } else if (!enabled) {
            bookmarks.deleteByAccountIdAndQuestionId(actor.accountId(), questionId);
        }
        return enabled;
    }

    Set<String> bookmarkedIds(Actor actor) {
        return actor.account() ? new HashSet<>(bookmarks.questionIds(actor.accountId())) : Set.of();
    }
    Api.QuestionView view(PracticeQuestion question, Set<String> bookmarked, Actor actor) {
        return new Api.QuestionView(question.id, question.jobId, question.type, question.difficulty, question.prompt,
            question.intent, question.answerGuide, question.followUps, question.tags, question.source,
            bookmarked.contains(question.id), "personal".equals(question.source) && Objects.equals(question.ownerId, actor.accountId()),
            question.version, question.createdAt);
    }
    Specification<PracticeQuestion> pool(Actor actor, String jobId, String type, String difficulty, String search,
                                          boolean bookmarked, boolean mine) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            Predicate publicQuestion = cb.equal(root.get("source"), "curated");
            if (actor.account()) {
                predicates.add(cb.or(publicQuestion, cb.equal(root.get("ownerId"), actor.accountId())));
            } else predicates.add(publicQuestion);
            if (jobId != null) predicates.add(cb.or(cb.isNull(root.get("jobId")), cb.equal(root.get("jobId"), jobId)));
            if (!type.equals("all") && !type.equals("mixed")) predicates.add(cb.equal(root.get("type"), type));
            if (!difficulty.equals("all")) predicates.add(cb.equal(root.get("difficulty"), difficulty));
            if (mine) predicates.add(cb.equal(root.get("ownerId"), actor.requireAccount()));
            if (bookmarked) {
                var subquery = query.subquery(String.class);
                var bookmark = subquery.from(QuestionBookmark.class);
                subquery.select(bookmark.get("questionId")).where(
                    cb.equal(bookmark.get("accountId"), actor.requireAccount()),
                    cb.equal(bookmark.get("questionId"), root.get("id")));
                predicates.add(cb.exists(subquery));
            }
            if (search != null && !search.isBlank()) {
                String escaped = search.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
                String pattern = "%" + escaped + "%";
                predicates.add(cb.or(cb.like(cb.lower(root.get("prompt")), pattern, '\\'),
                                     cb.like(cb.lower(root.get("intent")), pattern, '\\')));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
    List<PracticeQuestion> random(Actor actor, String jobId, String type, String difficulty, String source, int count) {
        if (type.equals("mixed")) {
            List<PracticeQuestion> technical = randomOfType(actor, jobId, "technical", difficulty, source, count);
            List<PracticeQuestion> personality = randomOfType(actor, jobId, "personality", difficulty, source, count);
            List<PracticeQuestion> result = new ArrayList<>();
            int technicalTarget = Math.min(technical.size(), (count + 1) / 2);
            int personalityTarget = Math.min(personality.size(), count / 2);
            result.addAll(technical.subList(0, technicalTarget));
            result.addAll(personality.subList(0, personalityTarget));
            List<PracticeQuestion> remainder = new ArrayList<>(technical.subList(technicalTarget, technical.size()));
            remainder.addAll(personality.subList(personalityTarget, personality.size()));
            Collections.shuffle(remainder);
            result.addAll(remainder.subList(0, Math.min(count - result.size(), remainder.size())));
            Collections.shuffle(result);
            return result;
        }
        return randomOfType(actor, jobId, type, difficulty, source, count);
    }
    private List<PracticeQuestion> randomOfType(Actor actor, String jobId, String type, String difficulty, String source, int count) {
        var cb = em.getCriteriaBuilder();
        var query = cb.createQuery(PracticeQuestion.class);
        var root = query.from(PracticeQuestion.class);
        var filter = pool(actor, jobId, type, difficulty, "", source.equals("bookmarks"), source.equals("mine"));
        if (source.equals("review")) filter = filter.and(review.eligible(actor));
        query.select(root).where(filter.toPredicate(root, query, cb));
        query.orderBy(cb.asc(cb.function("random", Double.class)));
        return em.createQuery(query).setMaxResults(count).getResultList();
    }
}

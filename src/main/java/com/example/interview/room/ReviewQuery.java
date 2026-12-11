package com.example.interview.room;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.*;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

/** One definition of the latest completed, answered, explicitly rated attempt per visible question. */
@Repository
public class ReviewQuery {
    record Row(PracticeQuestion question, String answerText, String questionSnapshot, Instant completedAt,
               String sessionId, String answerId, String jobId) {}
    private final EntityManager em;
    public ReviewQuery(EntityManager em) { this.em = em; }

    Specification<PracticeQuestion> eligible(Actor actor) {
        return (question, query, cb) -> {
            Subquery<String> candidate = query.subquery(String.class);
            Root<PracticeAnswer> answer = candidate.from(PracticeAnswer.class);
            candidate.select(answer.get("id")).where(
                    cb.equal(answer.get("questionId"), question.get("id")),
                    latestAgain(answer, candidate, cb, actor));
            return cb.exists(candidate);
        };
    }

    List<Row> page(Actor actor, Specification<PracticeQuestion> visible, int page, int size) {
        var cb = em.getCriteriaBuilder();
        var query = cb.createTupleQuery();
        Root<PracticeQuestion> question = query.from(PracticeQuestion.class);
        Root<PracticeAnswer> answer = query.from(PracticeAnswer.class);
        Path<PracticeSession> session = answer.get("session");
        query.multiselect(question, answer.get("answerText"), answer.get("questionSnapshot"), session.get("completedAt"),
                          session.get("id"), answer.get("id"), session.get("jobId"))
                .where(visible.toPredicate(question, query, cb),
                       cb.equal(answer.get("questionId"), question.get("id")),
                       latestAgain(answer, query, cb, actor))
                .orderBy(cb.desc(session.get("completedAt")), cb.desc(session.get("id")), cb.asc(question.get("id")));
        return em.createQuery(query).setFirstResult(page * size).setMaxResults(size).getResultList().stream()
                .map(tuple -> new Row(tuple.get(0, PracticeQuestion.class), tuple.get(1, String.class),
                        tuple.get(2, String.class), tuple.get(3, Instant.class), tuple.get(4, String.class),
                        tuple.get(5, String.class), tuple.get(6, String.class))).toList();
    }

    private Predicate latestAgain(Root<PracticeAnswer> answer, AbstractQuery<?> query, CriteriaBuilder cb, Actor actor) {
        Path<PracticeSession> session = answer.get("session");
        Subquery<String> newer = query.subquery(String.class);
        Root<PracticeAnswer> other = newer.from(PracticeAnswer.class);
        Path<PracticeSession> otherSession = other.get("session");
        Predicate later = cb.or(
                cb.greaterThan(otherSession.<Instant>get("completedAt"), session.<Instant>get("completedAt")),
                cb.and(cb.equal(otherSession.get("completedAt"), session.get("completedAt")),
                       cb.greaterThan(otherSession.<String>get("id"), session.<String>get("id"))));
        newer.select(other.get("id")).where(
                cb.equal(other.get("questionId"), answer.get("questionId")),
                evaluated(other, cb, actor), later);
        return cb.and(evaluated(answer, cb, actor), cb.equal(answer.get("selfRating"), "again"), cb.not(cb.exists(newer)));
    }

    private Predicate evaluated(Root<PracticeAnswer> answer, CriteriaBuilder cb, Actor actor) {
        Path<PracticeSession> session = answer.get("session");
        return cb.and(
                PracticeService.ownerScope(session.get("owner"), cb, actor),
                cb.equal(session.get("status"), "completed"),
                cb.equal(answer.get("status"), "answered"),
                cb.notEqual(answer.get("selfRating"), "unrated"));
    }
}

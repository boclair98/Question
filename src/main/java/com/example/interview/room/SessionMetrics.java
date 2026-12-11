package com.example.interview.room;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
public class SessionMetrics {
    record Totals(long completed, long answered, long seconds, Instant last) {}
    private final EntityManager em;
    public SessionMetrics(EntityManager em) { this.em = em; }
    Totals totals(Actor actor, Instant from, Instant until) {
        var cb = em.getCriteriaBuilder();
        var query = cb.createTupleQuery();
        var root = query.from(PracticeSession.class);
        var predicate = cb.and(PracticeService.owned(actor).toPredicate(root, query, cb), cb.equal(root.get("status"), "completed"));
        if (from != null) predicate = cb.and(predicate, cb.greaterThanOrEqualTo(root.get("completedAt"), from));
        if (until != null) predicate = cb.and(predicate, cb.lessThan(root.get("completedAt"), until));
        query.multiselect(cb.count(root), cb.sumAsLong(root.get("answeredCount")), cb.sum(root.<Long>get("practiceSeconds")),
                          cb.greatest(root.<Instant>get("completedAt"))).where(predicate);
        Tuple tuple = em.createQuery(query).getSingleResult();
        return new Totals(number(tuple.get(0)), number(tuple.get(1)), number(tuple.get(2)), (Instant) tuple.get(3));
    }
    List<Api.JobStats> byJob(Actor actor) {
        var cb = em.getCriteriaBuilder();
        var query = cb.createTupleQuery();
        var root = query.from(PracticeSession.class);
        query.multiselect(root.get("jobId"), cb.greatest(root.<String>get("jobName")), cb.count(root), cb.sumAsLong(root.get("answeredCount")))
             .where(cb.and(PracticeService.owned(actor).toPredicate(root, query, cb), cb.equal(root.get("status"), "completed")))
             .groupBy(root.get("jobId")).orderBy(cb.desc(cb.count(root)), cb.asc(root.get("jobId")));
        return em.createQuery(query).getResultList().stream().map(tuple ->
            new Api.JobStats((String) tuple.get(0), (String) tuple.get(1), number(tuple.get(2)), number(tuple.get(3)))).toList();
    }
    private static long number(Object value) { return value == null ? 0 : ((Number) value).longValue(); }
}

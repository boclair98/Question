package com.example.interview.room;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

interface AccountRepository extends JpaRepository<Account, String> {
    Optional<Account> findByEmail(String email);
    boolean existsByEmail(String email);
}
interface OwnerRepository extends JpaRepository<PracticeOwner, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from PracticeOwner o where o.id = :id")
    Optional<PracticeOwner> lockById(@Param("id") String id);
    @Query("select o.id from PracticeOwner o where o.accountId is null and o.lastSeenAt < :before")
    List<String> expiredGuestIds(@Param("before") Instant before);
}
interface GroupRepository extends JpaRepository<JobGroup, String> {}
interface JobRepository extends JpaRepository<JobRole, String> {}
interface CatalogMetadataRepository extends JpaRepository<CatalogMetadata, String> {}
interface QuestionRepository extends JpaRepository<PracticeQuestion, String>, JpaSpecificationExecutor<PracticeQuestion> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from PracticeQuestion q where q.id = :id")
    Optional<PracticeQuestion> lockById(@Param("id") String id);
    @Query("select q.jobId, count(q) from PracticeQuestion q where q.source = 'curated' group by q.jobId")
    List<Object[]> publicCounts();
    List<PracticeQuestion> findByOwnerIdOrderByCreatedAtAsc(String ownerId);
    long countBySource(String source);
}
interface BookmarkRepository extends JpaRepository<QuestionBookmark, String> {
    boolean existsByAccountIdAndQuestionId(String accountId, String questionId);
    void deleteByAccountIdAndQuestionId(String accountId, String questionId);
    long countByAccountId(String accountId);
    @Query("select b.questionId from QuestionBookmark b where b.accountId = :accountId")
    List<String> questionIds(@Param("accountId") String accountId);
}
interface PracticeSessionRepository extends JpaRepository<PracticeSession, String>, JpaSpecificationExecutor<PracticeSession> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from PracticeSession s where s.id = :id")
    Optional<PracticeSession> lockById(@Param("id") String id);
}

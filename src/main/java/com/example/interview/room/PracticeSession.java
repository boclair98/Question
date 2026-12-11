package com.example.interview.room;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "room_practice_sessions", uniqueConstraints = @UniqueConstraint(columnNames = {"owner_id", "request_id"}))
public class PracticeSession {
    @Id String id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "owner_id") PracticeOwner owner;
    @Column(name = "request_id", nullable = false) String requestId;
    @Column(name = "request_fingerprint", nullable = false, length = 64) String requestFingerprint;
    @Column(name = "job_id", nullable = false, length = 80) String jobId;
    @Column(name = "job_name", nullable = false, length = 100) String jobName;
    @Column(name = "session_type", nullable = false, length = 20) String type;
    @Column(nullable = false, length = 20) String difficulty;
    @Column(nullable = false, length = 10) String mode;
    @Column(name = "read_seconds", nullable = false) int readSeconds;
    @Column(name = "answer_seconds", nullable = false) int answerSeconds;
    @Column(name = "requested_count", nullable = false) int requestedCount;
    @Column(name = "question_count", nullable = false) int questionCount;
    @Column(name = "answered_count", nullable = false) int answeredCount;
    @Column(name = "skipped_count", nullable = false) int skippedCount;
    @Column(name = "practice_seconds", nullable = false) long practiceSeconds;
    @Column(nullable = false, length = 20) String status;
    @Column(name = "created_at", nullable = false) Instant createdAt;
    @Column(name = "updated_at", nullable = false) Instant updatedAt;
    @Column(name = "completed_at") Instant completedAt;
    @Version long version;
    @OneToMany(mappedBy = "session", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("positionIndex ASC")
    List<PracticeAnswer> answers = new ArrayList<>();
}

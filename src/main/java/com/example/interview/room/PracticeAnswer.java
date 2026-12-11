package com.example.interview.room;

import jakarta.persistence.*;

@Entity
@Table(name = "room_practice_answers",
       uniqueConstraints = {@UniqueConstraint(columnNames = {"session_id", "position_index"}),
                            @UniqueConstraint(columnNames = {"session_id", "question_id"})})
public class PracticeAnswer {
    @Id String id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "session_id") PracticeSession session;
    @Column(name = "position_index", nullable = false) int positionIndex;
    @Column(name = "question_id", nullable = false, length = 80) String questionId;
    @Column(name = "question_snapshot", nullable = false, columnDefinition = "text") String questionSnapshot;
    @Column(name = "answer_text", nullable = false, columnDefinition = "text") String answerText;
    @Column(name = "self_rating", nullable = false, length = 20) String selfRating;
    @Column(name = "elapsed_seconds", nullable = false) int elapsedSeconds;
    @Column(nullable = false, length = 20) String status;
    @Version long version;
}

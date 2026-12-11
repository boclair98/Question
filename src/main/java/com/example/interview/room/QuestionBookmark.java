package com.example.interview.room;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "room_bookmarks", uniqueConstraints = @UniqueConstraint(columnNames = {"account_id", "question_id"}))
public class QuestionBookmark {
    @Id String id;
    @Column(name = "account_id", nullable = false) String accountId;
    @Column(name = "question_id", nullable = false, length = 80) String questionId;
    @Column(name = "created_at", nullable = false) Instant createdAt;
}

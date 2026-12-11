package com.example.interview.room;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.List;

@Entity
@Table(name = "room_questions")
public class PracticeQuestion {
    @Id @Column(length = 80) String id;
    @Column(name = "job_id", length = 80) String jobId;
    @Column(name = "question_type", nullable = false, length = 20) String type;
    @Column(nullable = false, length = 20) String difficulty;
    @Column(nullable = false, length = 2000) String prompt;
    @Column(nullable = false, length = 2000) String intent;
    @Convert(converter = StringListConverter.class) @Column(name = "answer_guide", nullable = false, columnDefinition = "text") List<String> answerGuide;
    @Convert(converter = StringListConverter.class) @Column(name = "follow_ups", nullable = false, columnDefinition = "text") List<String> followUps;
    @Convert(converter = StringListConverter.class) @Column(nullable = false, columnDefinition = "text") List<String> tags;
    @Column(nullable = false, length = 20) String source;
    @Column(name = "owner_id") String ownerId;
    @Column(name = "created_at", nullable = false) Instant createdAt;
    @Version long version;
}

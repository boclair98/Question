package com.example.interview.room;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "room_owners")
public class PracticeOwner {
    @Id String id;
    @Column(name = "account_id") String accountId;
    @Column(name = "created_at", nullable = false) Instant createdAt;
    @Column(name = "last_seen_at", nullable = false) Instant lastSeenAt;
}

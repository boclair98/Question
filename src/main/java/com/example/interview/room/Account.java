package com.example.interview.room;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "room_accounts")
public class Account {
    @Id String id;
    @Column(nullable = false, length = 40) String name;
    @Column(nullable = false, unique = true, length = 254) String email;
    @Column(name = "password_hash", nullable = false) String passwordHash;
    @Column(name = "credential_revision", nullable = false) long credentialRevision;
    @Column(name = "preferred_job", length = 80) String preferredJob;
    @Column(name = "created_at", nullable = false) Instant createdAt;
    @Version long version;
}

package com.example.interview.room;

import jakarta.persistence.*;

@Entity
@Table(name = "room_job_groups")
public class JobGroup {
    @Id @Column(length = 80) String id;
    @Column(nullable = false, length = 100) String name;
    @Column(name = "sort_order", nullable = false) int sortOrder;
}

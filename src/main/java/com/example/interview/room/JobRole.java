package com.example.interview.room;

import jakarta.persistence.*;
import java.util.List;

@Entity
@Table(name = "room_jobs")
public class JobRole {
    @Id @Column(length = 80) String id;
    @Column(nullable = false, length = 100) String name;
    @Column(name = "group_id", nullable = false, length = 80) String groupId;
    @Column(nullable = false, length = 2000) String description;
    @Convert(converter = StringListConverter.class) @Column(nullable = false, columnDefinition = "text") List<String> tags;
    @Column(name = "sort_order", nullable = false) int sortOrder;
}

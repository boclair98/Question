package com.example.interview.room;

import jakarta.persistence.*;

@Entity
@Table(name = "room_catalog_metadata")
public class CatalogMetadata {
    @Id String id;
    @Column(name = "catalog_version", nullable = false, length = 80) String catalogVersion;
}

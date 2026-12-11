package com.example.interview.room;

import java.util.*;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogService {
    private static final Map<String, String> ALIASES = Map.of(
            "developer", "backend", "designer", "product-design", "marketing", "performance-marketing",
            "semiconductor", "semiconductor-process");
    private final JobRepository jobs;
    private final GroupRepository groups;
    private final QuestionRepository questions;
    private final CatalogMetadataRepository metadata;
    public CatalogService(JobRepository jobs, GroupRepository groups, QuestionRepository questions,
                          CatalogMetadataRepository metadata) {
        this.jobs = jobs; this.groups = groups; this.questions = questions; this.metadata = metadata;
    }
    @Transactional(readOnly = true)
    public Api.Catalog catalog() {
        Map<String, Long> counts = new HashMap<>();
        for (Object[] row : questions.publicCounts()) counts.put((String) row[0], ((Number) row[1]).longValue());
        long common = counts.getOrDefault(null, 0L);
        List<Api.JobView> views = jobs.findAll(Sort.by("sortOrder", "id")).stream()
            .map(job -> new Api.JobView(job.id, job.name, job.groupId, job.description, job.tags, common + counts.getOrDefault(job.id, 0L))).toList();
        return new Api.Catalog(groups.findAll(Sort.by("sortOrder", "id")).stream()
                .map(group -> new Api.GroupView(group.id, group.name)).toList(), views,
                Map.of("jobs", (long) views.size(), "questions", questions.countBySource("curated")));
    }
    @Transactional(readOnly = true)
    public String version() { return metadata.findById("main").map(value -> value.catalogVersion).orElse("unseeded"); }
    JobRole job(String id) {
        String canonical = ALIASES.getOrDefault(id, id);
        return jobs.findById(canonical).orElseThrow(() -> ApiException.invalid("jobId", "지원하는 직무를 선택해 주세요."));
    }
    String filterJob(String id) {
        if (id == null || id.equals("all")) return null;
        return job(id).id;
    }
}

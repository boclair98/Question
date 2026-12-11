package com.example.interview.room;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class CatalogSeeder implements ApplicationRunner {
    record Seed(String version, List<GroupSeed> groups, List<JobSeed> jobs, List<QuestionSeed> questions) {}
    record GroupSeed(String id, String name) {}
    record JobSeed(String id, String name, String groupId, String description, List<String> tags) {}
    record QuestionSeed(String id, String jobId, String type, String difficulty, String prompt, String intent,
                        List<String> answerGuide, List<String> followUps, List<String> tags) {}
    private final GroupRepository groups;
    private final JobRepository jobs;
    private final QuestionRepository questions;
    private final CatalogMetadataRepository metadata;
    private final ObjectMapper json;
    private final Clock clock;
    public CatalogSeeder(GroupRepository groups, JobRepository jobs, QuestionRepository questions,
                         CatalogMetadataRepository metadata, ObjectMapper json, Clock clock) {
        this.groups = groups; this.jobs = jobs; this.questions = questions; this.metadata = metadata; this.json = json; this.clock = clock;
    }
    @Override @Transactional
    public void run(ApplicationArguments args) throws Exception {
        Seed seed;
        try (var stream = new ClassPathResource("data/catalog.json").getInputStream()) { seed = json.readValue(stream, Seed.class); }
        Set<String> groupIds = new HashSet<>(), jobIds = new HashSet<>(), questionIds = new HashSet<>();
        int order = 0;
        for (GroupSeed item : seed.groups()) {
            if (!groupIds.add(item.id())) throw new IllegalStateException("Duplicate catalog group ID");
            JobGroup group = groups.findById(item.id()).orElseGet(JobGroup::new);
            group.id = item.id(); group.name = item.name(); group.sortOrder = order++;
            groups.save(group);
        }
        groups.flush();
        order = 0;
        for (JobSeed item : seed.jobs()) {
            if (!jobIds.add(item.id()) || !groupIds.contains(item.groupId())) throw new IllegalStateException("Invalid catalog job ID/group");
            JobRole job = jobs.findById(item.id()).orElseGet(JobRole::new);
            job.id = item.id(); job.name = item.name(); job.groupId = item.groupId();
            job.description = item.description(); job.tags = item.tags(); job.sortOrder = order++;
            jobs.save(job);
        }
        jobs.flush();
        for (QuestionSeed item : seed.questions()) {
            if (!questionIds.add(item.id()) || (item.jobId() != null && !jobIds.contains(item.jobId()))) throw new IllegalStateException("Invalid catalog question ID/job");
            Rules.choice("type", item.type(), "technical", "personality");
            Rules.choice("difficulty", item.difficulty(), "basic", "intermediate", "advanced");
            PracticeQuestion question = questions.findById(item.id()).orElseGet(PracticeQuestion::new);
            if (question.id != null && !"curated".equals(question.source)) throw new IllegalStateException("Catalog collides with personal question");
            question.id = item.id(); question.jobId = item.jobId(); question.type = item.type(); question.difficulty = item.difficulty();
            question.prompt = item.prompt(); question.intent = item.intent(); question.answerGuide = item.answerGuide();
            question.followUps = item.followUps(); question.tags = item.tags(); question.source = "curated"; question.ownerId = null;
            if (question.createdAt == null) question.createdAt = clock.instant();
            questions.save(question);
        }
        CatalogMetadata version = metadata.findById("main").orElseGet(CatalogMetadata::new);
        version.id = "main"; version.catalogVersion = seed.version(); metadata.save(version);
    }
}

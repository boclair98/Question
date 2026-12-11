package com.example.interview.room;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public final class Api {
    private Api() {}
    public record UserView(String id, String name, String email, String preferredJob) {}
    public record CsrfView(String token, String headerName, String parameterName) {}
    public record Bootstrap(UserView user, CsrfView csrf, boolean guest, String catalogVersion) {}
    public record GroupView(String id, String name) {}
    public record JobView(String id, String name, String groupId, String description, List<String> tags, long questionCount) {}
    public record Catalog(List<GroupView> groups, List<JobView> jobs, Map<String, Long> totals) {}
    public record QuestionView(String id, String jobId, String type, String difficulty, String prompt, String intent,
                               List<String> answerGuide, List<String> followUps, List<String> tags,
                               String source, boolean bookmarked, boolean owned, long version, Instant createdAt) {}
    public record PageView<T>(List<T> items, int page, int size, long totalElements, int totalPages) {}
    public record AnswerView(String id, int index, QuestionView question, String answerText, String selfRating,
                             int elapsedSeconds, String status, long version, boolean questionAvailable) {}
    public record RecordingClip(String id, String mediaType, int durationMs, int byteCount) {}
    public record RecordingState(long revision, RecordingClip clip) {}
    public record ReviewQueueItem(QuestionView question, String lastAnswerText, String previousQuestionPrompt,
                                  String selfRating, Instant lastPracticedAt, String previousSessionId,
                                  String previousAnswerId, JobView job, RecordingClip recording) {}
    public record SessionJob(String id, String name) {}
    public record SessionView(String id, SessionJob job, String type, String difficulty, String mode,
                              int readSeconds, int answerSeconds, int requestedCount, int questionCount,
                              int answeredCount, int skippedCount, String status, Instant createdAt,
                              Instant completedAt, List<AnswerView> items, long version, String ownerKind,
                              Map<String, RecordingState> recordings) {}
    public record SessionSummary(String id, SessionJob job, String type, String difficulty, String mode,
                                 int readSeconds, int answerSeconds, int requestedCount, int questionCount,
                                 int answeredCount, int skippedCount, String status, Instant createdAt,
                                 Instant completedAt, long version, String ownerKind) {}
    public record DayStats(LocalDate date, long sessions, long answered, long seconds) {}
    public record JobStats(String jobId, String name, long completed, long answered) {}
    public record Dashboard(long completedSessions, long answeredQuestions, long practiceSeconds, long bookmarkedCount,
                            Instant lastPracticedAt, List<SessionSummary> recentSessions, List<DayStats> weekly,
                            List<JobStats> byJob, SessionSummary activeSession, long reviewQuestionCount) {}
    public record RegisterRequest(@NotBlank @Size(min = 2, max = 40) String name,
                                  @NotBlank @Email @Size(max = 254) String email,
                                  @NotBlank @Size(min = 8, max = 128) String password) {}
    public record AccountRequest(@NotBlank @Size(min = 2, max = 40) String name, @Size(max = 80) String preferredJob) {}
    public record PasswordRequest(@NotBlank @Size(max = 128) String currentPassword,
                                  @NotBlank @Size(min = 8, max = 128) String newPassword) {}
    public record DeleteAccountRequest(@NotBlank @Size(max = 128) String password) {}
    public record QuestionRequest(@Size(max = 80) String jobId, @NotBlank String type, @NotBlank String difficulty,
                                  @NotBlank @Size(min = 10, max = 2000) String prompt,
                                  @Size(max = 2000) String intent,
                                  @Size(max = 10) List<@NotBlank @Size(max = 1000) String> answerGuide,
                                  @Size(max = 10) List<@NotBlank @Size(max = 1000) String> followUps,
                                  @Size(max = 10) List<@NotBlank @Size(max = 40) String> tags,
                                  @PositiveOrZero Long version) {}
    public record CreateSessionRequest(@NotBlank @Size(max = 80) String jobId, @NotBlank String type,
                                       @NotBlank String difficulty, @NotNull Integer questionCount,
                                       @NotNull Integer readSeconds, @NotNull Integer answerSeconds,
                                       @NotBlank String mode, @NotBlank String source,
                                       @NotBlank @Pattern(regexp = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}") String requestId,
                                       @Size(max = 10) List<@NotBlank @Size(max = 80) String> questionIds) {}
    public record AnswerRequest(@NotNull @Size(max = 10000) String answerText, @NotBlank String selfRating,
                                @NotNull @Min(0) @Max(3600) Integer elapsedSeconds, @NotBlank String status,
                                @NotNull @PositiveOrZero Long version) {}
}

package com.example.interview.room;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ActiveProfiles("test")
class PracticeRoomApiTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired CatalogSeeder seeder;
    @Autowired GuestCleanup cleanup;
    @Autowired IdentityService identity;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired AuthenticationManager authenticationManager;
    @Autowired JdbcIndexedSessionRepository httpSessions;

    @BeforeEach void clearPersonalData() {
        jdbc.update("delete from room_accounts");
        jdbc.update("delete from room_owners");
        jdbc.update("delete from SPRING_SESSION_ATTRIBUTES");
        jdbc.update("delete from SPRING_SESSION");
    }
    class Client {
        final AtomicReference<Cookie> cookie = new AtomicReference<>();
        String token;
        String csrfHeader;
        Client() throws Exception { refresh(); }
        JsonNode refresh() throws Exception {
            JsonNode result = call("GET", "/api/bootstrap", null, 200);
            token = result.at("/csrf/token").asText(); csrfHeader = result.at("/csrf/headerName").asText();
            return result;
        }
        JsonNode register(String email) throws Exception {
            JsonNode value = call("POST", "/api/auth/register",
                    Map.of("name", "연습 사용자", "email", email, "password", "한글암호123456!"), 201);
            refresh(); return value;
        }
        JsonNode login(String email, String password, int expected) throws Exception {
            var builder = MockMvcRequestBuilders.post("/api/auth/login")
                .contentType("application/x-www-form-urlencoded").param("username", email).param("password", password);
            JsonNode result = perform(builder, true, expected);
            if (expected == 200) refresh();
            return result;
        }
        JsonNode call(String method, String path, Object body, int expected) throws Exception {
            var builder = MockMvcRequestBuilders.request(org.springframework.http.HttpMethod.valueOf(method), path);
            if (body != null) builder.contentType("application/json").content(json.writeValueAsBytes(body));
            return perform(builder, !method.equals("GET"), expected);
        }
        JsonNode perform(MockHttpServletRequestBuilder builder, boolean csrf, int expected) throws Exception {
            Cookie sessionCookie = cookie.get();
            if (sessionCookie != null) builder.cookie(sessionCookie);
            if (csrf && token != null) builder.header(csrfHeader, token);
            var result = mvc.perform(builder).andReturn();
            for (Cookie value : result.getResponse().getCookies()) {
                if (value.getName().equals("SESSION")) cookie.set(value.getMaxAge() == 0 ? null : value);
            }
            assertThat(result.getResponse().getStatus()).as("HTTP status for %s", result.getRequest().getRequestURI()).isEqualTo(expected);
            String content = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
            return content.isEmpty() ? json.nullNode() : json.readTree(content);
        }
    }
    Map<String, Object> settings(String requestId) {
        return new LinkedHashMap<>(Map.of("jobId", "backend", "type", "mixed", "difficulty", "all",
            "questionCount", 3, "readSeconds", 10, "answerSeconds", 60, "mode", "timed", "source", "all", "requestId", requestId));
    }
    Map<String, Object> custom(String prompt, Long version) {
        Map<String, Object> result = new LinkedHashMap<>(Map.of("jobId", "backend", "type", "technical", "difficulty", "basic",
            "prompt", prompt, "intent", "판단 근거를 확인하는 연습 질문", "answerGuide", List.of("문제를 설명한다", "검증을 말한다"),
            "followUps", List.of("다른 선택은 무엇인가요?"), "tags", List.of("개인 연습")));
        if (version != null) result.put("version", version);
        return result;
    }
    Map<String, Object> answerBody(JsonNode answer, String text, String status) {
        return Map.of("answerText", text, "selfRating", "okay", "elapsedSeconds", 35, "status", status, "version", answer.get("version").asLong());
    }
    JsonNode create(Client client) throws Exception {
        return client.call("POST", "/api/practice-sessions", settings(UUID.randomUUID().toString()), 201);
    }

    @Test void recordingReplaysOnlyForOwnerAndRejectsStaleWritesAfterDeletion() throws Exception {
        Client owner = new Client();
        Client stranger = new Client();
        JsonNode session = create(owner);
        String id = session.get("id").asText(), answerId = session.at("/items/0/id").asText();
        String sessionPath = "/api/practice-sessions/" + id;
        String recording = sessionPath + "/answers/" + answerId + "/recording/" + UUID.randomUUID();
        byte[] audio = webmEnvelope();

        owner.perform(recordingUpload(recording, 0, new byte[0]), true, 400);
        owner.perform(recordingUpload(recording, 0, new byte[RecordingStore.MAX_BYTES + 1]), true, 413);
        owner.perform(recordingUpload(recording, 0, audio), false, 403);
        stranger.perform(recordingUpload(recording, 0, audio), true, 404);
        JsonNode stored = owner.perform(recordingUpload(recording, 0, audio), true, 200);
        assertThat(owner.perform(recordingUpload(recording, 0, audio), true, 200)).isEqualTo(stored);
        assertThat(owner.call("GET", sessionPath, null, 200).at("/recordings/" + answerId)).isEqualTo(stored);
        assertThat(stored.at("/clip/byteCount").asInt()).isEqualTo(audio.length);
        byte[] changed = audio.clone();
        changed[changed.length - 1] = 9;
        owner.perform(recordingUpload(recording, 0, changed), true, 409);

        var replay = mvc.perform(MockMvcRequestBuilders.get(recording).cookie(owner.cookie.get())
                .header("Range", "bytes=0-3")).andReturn().getResponse();
        assertThat(replay.getStatus()).isEqualTo(206);
        assertThat(replay.getHeader("Content-Range")).isEqualTo("bytes 0-3/" + audio.length);
        assertThat(replay.getHeader("Cache-Control")).contains("no-store");
        assertThat(replay.getContentAsByteArray()).isEqualTo(Arrays.copyOf(audio, 4));
        stranger.call("GET", recording, null, 404);
        stranger.call("DELETE", recording, null, 404);
        owner.register("voice-owner@example.test");
        assertThat(owner.call("GET", sessionPath, null, 200).at("/recordings/" + answerId)).isEqualTo(stored);

        JsonNode removed = owner.call("DELETE", recording, null, 200);
        assertThat(removed.get("revision").asLong()).isEqualTo(2);
        assertThat(removed.get("clip").isNull()).isTrue();
        JsonNode stale = owner.perform(recordingUpload(recording, 0, audio), true, 409);
        assertThat(stale.get("code").asText()).isEqualTo("RECORDING_CHANGED");
        owner.call("GET", recording, null, 404);
        owner.call("DELETE", "/api/history/" + id, null, 200);
        assertThat(jdbc.queryForObject("select count(*) from room_answer_recordings", Long.class)).isZero();
    }

    @Test void completionClosesNewRecordingsAndKeepsCommittedAudio() throws Exception {
        Client owner = new Client();
        JsonNode session = create(owner);
        String path = "/api/practice-sessions/" + session.get("id").asText();
        String first = path + "/answers/" + session.at("/items/0/id").asText() + "/recording/";
        String clip = first + UUID.randomUUID();
        byte[] audio = webmEnvelope();
        JsonNode committed = owner.perform(recordingUpload(clip, 0, audio), true, 200);
        for (JsonNode answer : session.get("items")) {
            owner.call("PUT", path + "/answers/" + answer.get("id").asText(), answerBody(answer, "", "answered"), 200);
        }
        owner.call("POST", path + "/complete", Map.of(), 200);
        JsonNode late = owner.perform(recordingUpload(first + UUID.randomUUID(), 1, audio), true, 409);
        assertThat(late.get("code").asText()).isEqualTo("SESSION_CLOSED");
        assertThat(owner.perform(recordingUpload(clip, 0, audio), true, 200)).isEqualTo(committed);
        assertThat(mvc.perform(MockMvcRequestBuilders.get(clip).cookie(owner.cookie.get())).andReturn()
                .getResponse().getContentAsByteArray()).isEqualTo(audio);
        owner.call("DELETE", clip, null, 200);
        owner.call("GET", clip, null, 404);
    }

    private static MockHttpServletRequestBuilder recordingUpload(String path, long revision, byte[] audio) {
        return MockMvcRequestBuilders.put(path).param("revision", Long.toString(revision)).param("durationMs", "1400")
                .contentType("audio/webm;codecs=opus").content(audio);
    }

    // Test envelope checks and binary transport here; browser verification uses decodable audio.
    private static byte[] webmEnvelope() {
        return Arrays.copyOf(new byte[] {0x1a, 0x45, (byte) 0xdf, (byte) 0xa3}, 128);
    }

    @Test void guestCsrfAndAccountAdoptionUseDurableServerOwnership() throws Exception {
        Client guest = new Client();
        assertThat(guest.refresh().get("guest").asBoolean()).isTrue();
        JsonNode created = create(guest);
        String id = created.get("id").asText();
        assertThat(created.get("items")).hasSize(3);
        assertThat(created.get("ownerKind").asText()).isEqualTo("guest");
        int technical = 0, personality = 0;
        for (JsonNode answer : created.get("items")) {
            if (answer.at("/question/type").asText().equals("technical")) technical++;
            else if (answer.at("/question/type").asText().equals("personality")) personality++;
        }
        assertThat(technical).isEqualTo(2);
        assertThat(personality).isEqualTo(1);
        Client stranger = new Client();
        stranger.call("GET", "/api/practice-sessions/" + id, null, 404);
        guest.perform(MockMvcRequestBuilders.post("/api/practice-sessions").contentType("application/json")
                .content(json.writeValueAsBytes(settings(UUID.randomUUID().toString()))), false, 403);
        String beforeCookie = guest.cookie.get().getValue();
        guest.register("Adopt@Example.test");
        assertThat(guest.cookie.get().getValue()).isNotEqualTo(beforeCookie);
        assertThat(guest.refresh().at("/user/email").asText()).isEqualTo("adopt@example.test");
        assertThat(guest.call("GET", "/api/practice-sessions/" + id, null, 200).get("ownerKind").asText()).isEqualTo("account");
        guest.call("POST", "/api/auth/logout", Map.of(), 200);
        guest.refresh();
        guest.call("GET", "/api/practice-sessions/" + id, null, 404);
        // A second guest's record is also adopted when logging in to an existing account.
        JsonNode another = create(guest);
        guest.login("adopt@example.test", "한글암호123456!", 200);
        assertThat(guest.call("GET", "/api/history", null, 200).get("totalElements").asInt()).isEqualTo(2);
        guest.call("GET", "/api/practice-sessions/" + another.get("id").asText(), null, 200);
    }

    @Test void privateQuestionOwnershipBookmarksAndSnapshotSurviveQuestionDeletion() throws Exception {
        Client owner = new Client(); owner.register("owner@example.test");
        Client other = new Client(); other.register("other@example.test");
        JsonNode question = owner.call("POST", "/api/questions", custom("직접 작성한 질문의 검증 방법을 설명해 주세요.", null), 201);
        String qid = question.get("id").asText();
        other.call("GET", "/api/questions/" + qid, null, 404);
        other.call("PUT", "/api/questions/" + qid, custom("다른 사용자의 질문은 변경할 수 없어야 합니다.", 0L), 404);
        assertThat(other.call("GET", "/api/questions?mine=true", null, 200).get("totalElements").asInt()).isZero();
        owner.call("POST", "/api/bookmarks/" + qid, Map.of(), 200);
        owner.call("POST", "/api/bookmarks/" + qid, Map.of(), 200);
        assertThat(owner.call("GET", "/api/questions?bookmarked=true", null, 200).get("totalElements").asInt()).isEqualTo(1);
        Map<String, Object> setup = settings(UUID.randomUUID().toString()); setup.put("source", "mine");
        JsonNode session = owner.call("POST", "/api/practice-sessions", setup, 201);
        assertThat(session.get("requestedCount").asInt()).isEqualTo(3);
        assertThat(session.get("questionCount").asInt()).isEqualTo(1);
        JsonNode updated = owner.call("PUT", "/api/questions/" + qid, custom("수정 후 질문 내용으로 원본을 변경했습니다.", 0L), 200);
        JsonNode conflict = owner.call("PUT", "/api/questions/" + qid, custom("낡은 버전은 현재 질문을 덮어쓰지 못합니다.", 0L), 409);
        assertThat(conflict.at("/current/version").asLong()).isEqualTo(updated.get("version").asLong());
        owner.call("DELETE", "/api/questions/" + qid + "?version=" + updated.get("version").asLong(), null, 200);
        owner.call("GET", "/api/questions/" + qid, null, 404);
        JsonNode saved = owner.call("GET", "/api/practice-sessions/" + session.get("id").asText(), null, 200);
        assertThat(saved.at("/items/0/question/prompt").asText()).isEqualTo(question.get("prompt").asText());
        assertThat(saved.at("/items/0/question/answerGuide/0").asText()).isEqualTo("문제를 설명한다");
        assertThat(saved.at("/items/0/question/bookmarked").asBoolean()).isFalse();
        assertThat(owner.call("GET", "/api/dashboard", null, 200).get("bookmarkedCount").asInt()).isZero();
    }

    @Test void answerConflictsCompletionStatisticsAndClosedSessionRules() throws Exception {
        Client client = new Client();
        JsonNode session = create(client);
        String id = session.get("id").asText();
        client.call("POST", "/api/practice-sessions/" + id + "/complete", Map.of(), 422);
        JsonNode first = session.at("/items/0");
        String path = "/api/practice-sessions/" + id + "/answers/" + first.get("id").asText();
        JsonNode saved = client.call("PUT", path, answerBody(first, "저장된 실제 답변", "answered"), 200);
        JsonNode conflict = client.call("PUT", path, answerBody(first, "낡은 덮어쓰기", "draft"), 409);
        assertThat(conflict.at("/current/answerText").asText()).isEqualTo("저장된 실제 답변");
        assertThat(conflict.at("/current/version").asLong()).isEqualTo(saved.get("version").asLong());
        for (int i = 1; i < session.get("items").size(); i++) {
            JsonNode answer = session.get("items").get(i);
            client.call("PUT", "/api/practice-sessions/" + id + "/answers/" + answer.get("id").asText(),
                    answerBody(answer, "", i == 1 ? "answered" : "skipped"), 200);
        }
        JsonNode completed = client.call("POST", "/api/practice-sessions/" + id + "/complete", Map.of(), 200);
        assertThat(completed.get("answeredCount").asInt()).isEqualTo(2);
        assertThat(completed.get("skippedCount").asInt()).isEqualTo(1);
        JsonNode repeat = client.call("POST", "/api/practice-sessions/" + id + "/complete", Map.of(), 200);
        assertThat(repeat.get("completedAt")).isEqualTo(completed.get("completedAt"));
        client.call("PUT", path, answerBody(saved, "완료 후 수정", "draft"), 409);
        JsonNode dashboard = client.call("GET", "/api/dashboard", null, 200);
        assertThat(dashboard.get("completedSessions").asLong()).isEqualTo(1);
        assertThat(dashboard.get("answeredQuestions").asLong()).isEqualTo(2);
        assertThat(dashboard.get("practiceSeconds").asLong()).isEqualTo(105);
        assertThat(dashboard.get("weekly")).hasSize(7);
        client.call("DELETE", "/api/history/" + id, null, 200);
        assertThat(client.call("GET", "/api/dashboard", null, 200).get("completedSessions").asInt()).isZero();
    }

    @Test void trulyConcurrentCreationAndAnswerWritesPreserveIdempotencyAndVersions() throws Exception {
        Client client = new Client(); client.register("races@example.test");
        Map<String, Object> setup = settings(UUID.randomUUID().toString());
        List<JsonNode> creations = race(
            () -> client.call("POST", "/api/practice-sessions", setup, 201),
            () -> client.call("POST", "/api/practice-sessions", setup, 201));
        assertThat(creations.get(0).get("id")).isEqualTo(creations.get(1).get("id"));
        assertThat(client.call("GET", "/api/history", null, 200).get("totalElements").asInt()).isEqualTo(1);
        Map<String, Object> changed = new LinkedHashMap<>(setup); changed.put("mode", "free");
        client.call("POST", "/api/practice-sessions", changed, 409);
        JsonNode session = creations.get(0);
        String id = session.get("id").asText();
        JsonNode first = session.at("/items/0");
        String path = "/api/practice-sessions/" + id + "/answers/" + first.get("id").asText();
        List<Integer> statuses = race(
            () -> rawStatus(client, "PUT", path, answerBody(first, "첫 번째 동시에 저장", "answered")),
            () -> rawStatus(client, "PUT", path, answerBody(first, "두 번째 동시에 저장", "answered")));
        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(client.call("GET", "/api/practice-sessions/" + id, null, 200).at("/items/0/version").asLong()).isEqualTo(1);
    }

    @Test void concurrentCompleteAndLastAnswerNeverCompleteAnUnansweredSession() throws Exception {
        Client client = new Client();
        JsonNode session = create(client);
        String id = session.get("id").asText();
        for (int i = 0; i < 2; i++) {
            JsonNode answer = session.get("items").get(i);
            client.call("PUT", "/api/practice-sessions/" + id + "/answers/" + answer.get("id").asText(),
                    answerBody(answer, "", "answered"), 200);
        }
        JsonNode last = session.at("/items/2");
        List<Integer> statuses = race(
            () -> rawStatus(client, "PUT", "/api/practice-sessions/" + id + "/answers/" + last.get("id").asText(), answerBody(last, "", "answered")),
            () -> rawStatus(client, "POST", "/api/practice-sessions/" + id + "/complete", Map.of()));
        assertThat(statuses.get(0)).isEqualTo(200);
        assertThat(statuses.get(1)).isIn(200, 422);
        JsonNode completed = client.call("POST", "/api/practice-sessions/" + id + "/complete", Map.of(), 200);
        assertThat(completed.get("status").asText()).isEqualTo("completed");
        assertThat(completed.get("answeredCount").asInt()).isEqualTo(3);
        for (JsonNode answer : completed.get("items")) assertThat(answer.get("status").asText()).isEqualTo("answered");

        // The reverse transition is the stronger race: a stale edit must not turn a completed item back into a draft.
        JsonNode second = create(client);
        String secondId = second.get("id").asText();
        JsonNode savedFirst = null;
        for (JsonNode answer : second.get("items")) {
            JsonNode saved = client.call("PUT", "/api/practice-sessions/" + secondId + "/answers/" + answer.get("id").asText(),
                    answerBody(answer, "완료 전에 저장한 답변", "answered"), 200);
            if (savedFirst == null) savedFirst = saved;
        }
        JsonNode editTarget = savedFirst;
        List<Integer> reverse = race(
            () -> rawStatus(client, "PUT", "/api/practice-sessions/" + secondId + "/answers/" + editTarget.get("id").asText(),
                    answerBody(editTarget, "다시 작성 중", "draft")),
            () -> rawStatus(client, "POST", "/api/practice-sessions/" + secondId + "/complete", Map.of()));
        JsonNode finalState = client.call("GET", "/api/practice-sessions/" + secondId, null, 200);
        if (reverse.get(0) == 200) {
            assertThat(reverse.get(1)).isEqualTo(422);
            assertThat(finalState.get("status").asText()).isEqualTo("active");
            assertThat(finalState.at("/items/0/status").asText()).isEqualTo("draft");
        } else {
            assertThat(reverse.get(0)).isEqualTo(409);
            assertThat(reverse.get(1)).isEqualTo(200);
            assertThat(finalState.get("status").asText()).isEqualTo("completed");
            assertThat(finalState.at("/items/0/status").asText()).isEqualTo("answered");
        }
    }

    @Test void validationCatalogIdempotencyExportAndAccountDeletion() throws Exception {
        Client client = new Client();
        JsonNode before = client.call("GET", "/api/catalog", null, 200);
        seeder.run(null);
        assertThat(client.call("GET", "/api/catalog", null, 200).at("/totals/questions")).isEqualTo(before.at("/totals/questions"));
        assertThat(before.at("/totals/jobs").asInt()).isGreaterThanOrEqualTo(36);
        client.call("GET", "/api/questions?size=51", null, 400);
        client.call("GET", "/api/questions?type=unknown", null, 400);
        client.call("GET", "/api/questions?job=unknown", null, 400);
        assertThat(client.call("GET", "/api/questions?q=nonexistent-7ab05d3b", null, 200).get("totalElements").asInt()).isZero();
        client.call("GET", "/api/questions?mine=true", null, 401);
        Map<String, Object> badSettings = settings(UUID.randomUUID().toString());
        badSettings.put("questionCount", 4);
        client.call("POST", "/api/practice-sessions", badSettings, 400);
        badSettings.put("questionCount", 3.5);
        client.call("POST", "/api/practice-sessions", badSettings, 400);
        Map<String, Object> restricted = settings(UUID.randomUUID().toString());
        restricted.put("source", "mine");
        client.call("POST", "/api/practice-sessions", restricted, 401);
        client.register("cleanup@example.test");
        client.call("POST", "/api/practice-sessions", restricted, 422);
        JsonNode own = client.call("POST", "/api/questions", custom("계정 삭제 후 개인 정보가 정리되어야 합니다.", null), 201);
        JsonNode session = create(client);
        client.call("PUT", "/api/account", Map.of("name", "변경한 이름", "preferredJob", "developer"), 200);
        JsonNode export = client.call("GET", "/api/account/export", null, 200);
        assertThat(export.at("/user/preferredJob").asText()).isEqualTo("backend");
        assertThat(export.get("sessions")).hasSize(1);
        assertThat(export.toString()).doesNotContain("passwordHash", "password_hash", "ownerId", "requestFingerprint", "csrf");
        client.call("POST", "/api/account/password", Map.of("currentPassword", "wrongpass", "newPassword", "새로운암호123!"), 400);
        client.call("POST", "/api/account/password", Map.of("currentPassword", "한글암호123456!", "newPassword", "새로운암호123!"), 200);
        client.call("DELETE", "/api/account", Map.of("password", "새로운암호123!"), 200);
        client.refresh();
        client.call("GET", "/api/questions/" + own.get("id").asText(), null, 404);
        client.call("GET", "/api/practice-sessions/" + session.get("id").asText(), null, 404);
        assertThat(jdbc.queryForObject("select count(*) from room_accounts", Long.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from room_practice_answers", Long.class)).isZero();
        client.login("cleanup@example.test", "새로운암호123!", 401);
    }

    @Test void expiredGuestCleanupPreservesAccountAndFreshGuestData() throws Exception {
        Client old = new Client(); create(old);
        jdbc.update("update room_owners set last_seen_at = ? where account_id is null",
                java.sql.Timestamp.from(java.time.Instant.now().minus(8, java.time.temporal.ChronoUnit.DAYS)));
        Client fresh = new Client(); JsonNode freshSession = create(fresh);
        Client account = new Client(); account.register("retained@example.test"); JsonNode saved = create(account);
        cleanup.removeExpiredGuests();
        old.call("GET", "/api/history", null, 200);
        assertThat(old.call("GET", "/api/history", null, 200).get("totalElements").asInt()).isZero();
        fresh.call("GET", "/api/practice-sessions/" + freshSession.get("id").asText(), null, 200);
        account.call("GET", "/api/practice-sessions/" + saved.get("id").asText(), null, 200);
    }

    @Test void guestActivityCannotUndoConcurrentAccountAdoption() throws Exception {
        new Client();
        String guestId = jdbc.queryForObject("select id from room_owners where account_id is null", String.class);
        Client account = new Client();
        String accountId = account.register("adoption-race@example.test").get("id").asText();
        jdbc.update("update room_owners set last_seen_at = ? where id = ?",
                java.sql.Timestamp.from(java.time.Instant.now().minus(31, java.time.temporal.ChronoUnit.MINUTES)), guestId);
        MockHttpSession httpSession = new MockHttpSession();
        httpSession.setAttribute(IdentityService.GUEST_OWNER, guestId);
        MockHttpServletRequest request = new MockHttpServletRequest(); request.setSession(httpSession);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch activityRead = new CountDownLatch(1), releaseActivity = new CountDownLatch(1), adoptionStarted = new CountDownLatch(1);
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        try {
            Future<Actor> activity = executor.submit(() -> transaction.execute(status -> {
                Actor actor = identity.actor(request);
                activityRead.countDown();
                try {
                    if (!releaseActivity.await(20, TimeUnit.SECONDS)) throw new IllegalStateException("Activity barrier timed out");
                } catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw new IllegalStateException(ex); }
                return actor;
            }));
            assertThat(activityRead.await(20, TimeUnit.SECONDS)).isTrue();
            Future<?> adoption = executor.submit(() -> {
                adoptionStarted.countDown(); identity.adoptGuest(new Actor(null, guestId), accountId, 0);
            });
            assertThat(adoptionStarted.await(5, TimeUnit.SECONDS)).isTrue();
            // Adoption must wait on the activity transaction's guest row lock.
            assertThatThrownBy(() -> adoption.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            releaseActivity.countDown();
            activity.get(30, TimeUnit.SECONDS); adoption.get(30, TimeUnit.SECONDS);
            assertThat(jdbc.queryForObject("select account_id from room_owners where id = ?", String.class, guestId)).isEqualTo(accountId);
        } finally { releaseActivity.countDown(); executor.shutdownNow(); }
    }

    @Test void passwordRevisionRejectsOldAuthenticationPersistedAfterPasswordChange() throws Exception {
        Client current = new Client(); current.register("credential-race@example.test");
        // Browser B has validated the old password, but has not yet persisted its authenticated HTTP session.
        var delayedAuthentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("credential-race@example.test", "한글암호123456!"));
        current.call("POST", "/api/account/password",
                Map.of("currentPassword", "한글암호123456!", "newPassword", "변경후암호123!"), 200);
        // Persist B only after the password endpoint has already swept the old sessions.
        @SuppressWarnings({"rawtypes", "unchecked"})
        org.springframework.session.SessionRepository<org.springframework.session.Session> delayedStore =
                (org.springframework.session.SessionRepository) httpSessions;
        org.springframework.session.Session delayedSession = delayedStore.createSession();
        var oldContext = SecurityContextHolder.createEmptyContext(); oldContext.setAuthentication(delayedAuthentication);
        delayedSession.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, oldContext);
        delayedStore.save(delayedSession);
        Client late = new Client();
        late.cookie.set(new Cookie("SESSION", Base64.getEncoder().encodeToString(delayedSession.getId().getBytes(StandardCharsets.UTF_8))));
        JsonNode denied = late.call("GET", "/api/account/export", null, 401);
        assertThat(denied.get("code").asText()).isEqualTo("SESSION_EXPIRED");
        assertThat(late.refresh().get("guest").asBoolean()).isTrue();
        // The initiating browser's context was refreshed to the new credential revision without losing CSRF.
        current.call("GET", "/api/account/export", null, 200);
    }

    @Test void reviewQueueUsesLatestValidCompletedRatingsAndPagesDistinctQuestions() throws Exception {
        Client client = new Client(); client.register("review-latest@example.test");
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 3; i++) ids.add(client.call("POST", "/api/questions",
                custom("복습 검증 " + i + " 상황에서 판단 기준을 설명해 주세요.", null), 201).get("id").asText());
        JsonNode first = selected(client, ids);
        saveRatings(client, first, List.of("again", "again", "again"), List.of("answered", "answered", "answered"), "first");
        client.call("POST", "/api/practice-sessions/" + first.get("id").asText() + "/complete", Map.of(), 200);
        JsonNode later = selected(client, ids);
        saveRatings(client, later, List.of("okay", "unrated", "again"), List.of("answered", "answered", "skipped"), "later");
        client.call("POST", "/api/practice-sessions/" + later.get("id").asText() + "/complete", Map.of(), 200);
        JsonNode active = selected(client, List.of(ids.get(1)));
        saveRatings(client, active, List.of("confident"), List.of("answered"), "active");
        JsonNode abandoned = selected(client, List.of(ids.get(2)));
        saveRatings(client, abandoned, List.of("confident"), List.of("answered"), "abandoned");
        client.call("POST", "/api/practice-sessions/" + abandoned.get("id").asText() + "/abandon", Map.of(), 200);

        JsonNode page0 = client.call("GET", "/api/review-queue?page=0&size=1&job=backend&type=technical&difficulty=basic", null, 200);
        JsonNode page1 = client.call("GET", "/api/review-queue?page=1&size=1&job=backend&type=technical&difficulty=basic", null, 200);
        assertThat(page0.get("totalElements").asInt()).isEqualTo(2);
        assertThat(page0.get("totalPages").asInt()).isEqualTo(2);
        Set<String> actual = Set.of(page0.at("/items/0/question/id").asText(), page1.at("/items/0/question/id").asText());
        assertThat(actual).containsExactlyInAnyOrder(ids.get(1), ids.get(2));
        for (JsonNode item : List.of(page0.at("/items/0"), page1.at("/items/0"))) {
            assertThat(item.get("selfRating").asText()).isEqualTo("again");
            assertThat(item.get("previousSessionId").asText()).isEqualTo(first.get("id").asText());
            assertThat(item.get("lastAnswerText").asText()).startsWith("first:");
            assertThat(item.at("/job/id").asText()).isEqualTo("backend");
            assertThat(item.at("/job/questionCount").asLong()).isPositive();
        }
        assertThat(client.call("GET", "/api/dashboard", null, 200).get("reviewQuestionCount").asInt()).isEqualTo(2);
        client.call("POST", "/api/practice-sessions/" + active.get("id").asText() + "/complete", Map.of(), 200);
        assertThat(client.call("GET", "/api/review-queue", null, 200).get("totalElements").asInt()).isEqualTo(1);
        assertThat(client.call("GET", "/api/review-queue?q=unmatched-review-query", null, 200).get("totalElements").asInt()).isZero();
        client.call("GET", "/api/review-queue?size=51", null, 400);
        client.call("GET", "/api/review-queue?type=unknown", null, 400);
        client.call("DELETE", "/api/questions/" + ids.get(2) + "?version=0", null, 200);
        assertThat(client.call("GET", "/api/review-queue", null, 200).get("totalElements").asInt()).isZero();
        assertThat(client.call("GET", "/api/practice-sessions/" + first.get("id").asText(), null, 200)
                .at("/items/2/questionAvailable").asBoolean()).isFalse();
    }

    @Test void reviewQueueFollowsGuestAdoptionWithoutCrossOwnerInterference() throws Exception {
        Client guest = new Client();
        String id = guest.call("GET", "/api/questions?job=backend&type=technical&size=1", null, 200).at("/items/0/id").asText();
        JsonNode original = selected(guest, List.of(id));
        saveRatings(guest, original, List.of("again"), List.of("answered"), "guest");
        guest.call("POST", "/api/practice-sessions/" + original.get("id").asText() + "/complete", Map.of(), 200);
        assertThat(guest.call("GET", "/api/review-queue", null, 200).get("totalElements").asInt()).isEqualTo(1);
        Map<String, Object> guestReviewBody = settings(UUID.randomUUID().toString()); guestReviewBody.put("source", "review");
        JsonNode guestReview = guest.call("POST", "/api/practice-sessions", guestReviewBody, 201);
        assertThat(guestReview.get("questionCount").asInt()).isEqualTo(1);
        guest.call("DELETE", "/api/history/" + guestReview.get("id").asText(), null, 200);
        Client stranger = new Client();
        assertThat(stranger.call("GET", "/api/review-queue", null, 200).get("totalElements").asInt()).isZero();
        Client other = new Client(); other.register("review-other@example.test");
        JsonNode theirs = selected(other, List.of(id));
        saveRatings(other, theirs, List.of("confident"), List.of("answered"), "other");
        other.call("POST", "/api/practice-sessions/" + theirs.get("id").asText() + "/complete", Map.of(), 200);
        assertThat(guest.call("GET", "/api/review-queue", null, 200).get("totalElements").asInt()).isEqualTo(1);
        guest.register("review-adopted@example.test");
        assertThat(guest.call("GET", "/api/review-queue", null, 200).at("/items/0/previousSessionId").asText()).isEqualTo(original.get("id").asText());
        guest.call("POST", "/api/auth/logout", Map.of(), 200); guest.refresh();
        JsonNode secondGuest = selected(guest, List.of(id));
        saveRatings(guest, secondGuest, List.of("confident"), List.of("answered"), "second-guest");
        guest.call("POST", "/api/practice-sessions/" + secondGuest.get("id").asText() + "/complete", Map.of(), 200);
        guest.login("review-adopted@example.test", "한글암호123456!", 200);
        assertThat(guest.call("GET", "/api/review-queue", null, 200).get("totalElements").asInt()).isZero();
        assertThat(guest.call("GET", "/api/history", null, 200).get("totalElements").asInt()).isEqualTo(2);
    }

    @Test void selectedPracticePreservesOrderAndIdempotencyAcrossQuestionDeletion() throws Exception {
        Client owner = new Client(); owner.register("selected-owner@example.test");
        Client other = new Client(); other.register("selected-other@example.test");
        JsonNode first = owner.call("POST", "/api/questions", custom("선택한 첫 번째 개인 질문을 구체적으로 설명해 주세요.", null), 201);
        JsonNode second = owner.call("POST", "/api/questions", custom("선택한 두 번째 개인 질문의 판단 기준은 무엇인가요?", null), 201);
        String a = first.get("id").asText(), b = second.get("id").asText();
        Map<String, Object> body = selectedSettings(List.of(b, a), UUID.randomUUID().toString());
        List<JsonNode> duplicate = race(() -> owner.call("POST", "/api/practice-sessions", body, 201),
                () -> owner.call("POST", "/api/practice-sessions", body, 201));
        JsonNode session = duplicate.get(0);
        assertThat(duplicate.get(1).get("id")).isEqualTo(session.get("id"));
        assertThat(session.get("requestedCount").asInt()).isEqualTo(2);
        assertThat(session.at("/items/0/question/id").asText()).isEqualTo(b);
        assertThat(session.at("/items/1/question/id").asText()).isEqualTo(a);
        assertThat(session.at("/items/0/answerText").asText()).isEmpty();
        assertThat(session.at("/items/0/selfRating").asText()).isEqualTo("unrated");
        Map<String, Object> reordered = new LinkedHashMap<>(body); reordered.put("questionIds", List.of(a, b));
        assertThat(owner.call("POST", "/api/practice-sessions", reordered, 409).get("code").asText()).isEqualTo("REQUEST_ID_CONFLICT");
        owner.call("DELETE", "/api/questions/" + b + "?version=0", null, 200);
        JsonNode replay = owner.call("POST", "/api/practice-sessions", body, 201);
        assertThat(replay.get("id")).isEqualTo(session.get("id"));
        assertThat(replay.at("/items/0/question/prompt").asText()).isEqualTo(second.get("prompt").asText());
        assertThat(replay.at("/items/0/questionAvailable").asBoolean()).isFalse();
        assertThat(replay.at("/items/1/questionAvailable").asBoolean()).isTrue();
        owner.call("POST", "/api/practice-sessions", selectedSettings(List.of(b), UUID.randomUUID().toString()), 404);
        other.call("POST", "/api/practice-sessions", selectedSettings(List.of(a), UUID.randomUUID().toString()), 404);
        new Client().call("POST", "/api/practice-sessions", selectedSettings(List.of(a), UUID.randomUUID().toString()), 404);
        owner.call("POST", "/api/practice-sessions", selectedSettings(List.of(a, "missing-selected-question"), UUID.randomUUID().toString()), 404);
        owner.call("POST", "/api/practice-sessions", selectedSettings(List.of(a, a), UUID.randomUUID().toString()), 400);
        Map<String, Object> mismatch = selectedSettings(List.of(a), UUID.randomUUID().toString()); mismatch.put("questionCount", 2);
        owner.call("POST", "/api/practice-sessions", mismatch, 400);
        Map<String, Object> wrongJob = selectedSettings(List.of(a), UUID.randomUUID().toString()); wrongJob.put("jobId", "product-design");
        assertThat(owner.call("POST", "/api/practice-sessions", wrongJob, 422).get("code").asText()).isEqualTo("QUESTION_FILTER_MISMATCH");
        Map<String, Object> wrongType = selectedSettings(List.of(a), UUID.randomUUID().toString()); wrongType.put("type", "personality");
        owner.call("POST", "/api/practice-sessions", wrongType, 422);
        Map<String, Object> wrongLevel = selectedSettings(List.of(a), UUID.randomUUID().toString()); wrongLevel.put("difficulty", "advanced");
        owner.call("POST", "/api/practice-sessions", wrongLevel, 422);
        Map<String, Object> forbiddenIds = settings(UUID.randomUUID().toString()); forbiddenIds.put("questionIds", List.of());
        owner.call("POST", "/api/practice-sessions", forbiddenIds, 400);
        owner.call("POST", "/api/practice-sessions", selectedSettings(List.of(), UUID.randomUUID().toString()), 400);
        String common = owner.call("GET", "/api/questions?job=backend&type=personality&size=1", null, 200).at("/items/0/id").asText();
        JsonNode combined = selected(owner, List.of(a, common));
        assertThat(combined.at("/items/1/question/jobId").isNull()).isTrue();
        assertThat(combined.at("/job/id").asText()).isEqualTo("backend");

        // Historic non-selected request fingerprints must survive the added optional questionIds field.
        Map<String, Object> legacyBody = settings(UUID.randomUUID().toString());
        JsonNode legacy = owner.call("POST", "/api/practice-sessions", legacyBody, 201);
        String oldHash = HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(
                new Object[]{"backend", "mixed", "all", "timed", "all", 3, 10, 60})));
        jdbc.update("update room_practice_sessions set request_fingerprint = ? where id = ?", oldHash, legacy.get("id").asText());
        assertThat(owner.call("POST", "/api/practice-sessions", legacyBody, 201).get("id")).isEqualTo(legacy.get("id"));
    }

    @Test void reviewPracticeReusesCurrentQuestionAndAllowsExplicitSelectionAfterQueueChanges() throws Exception {
        Client client = new Client(); client.register("review-pool@example.test");
        JsonNode question = client.call("POST", "/api/questions", custom("수정 전 질문의 경험과 판단을 구체적으로 설명해 주세요.", null), 201);
        String id = question.get("id").asText();
        JsonNode again = selected(client, List.of(id));
        saveRatings(client, again, List.of("again"), List.of("answered"), "old-answer");
        client.call("POST", "/api/practice-sessions/" + again.get("id").asText() + "/complete", Map.of(), 200);
        JsonNode okay = selected(client, List.of(id));
        saveRatings(client, okay, List.of("okay"), List.of("answered"), "resolved");
        client.call("POST", "/api/practice-sessions/" + okay.get("id").asText() + "/complete", Map.of(), 200);
        assertThat(client.call("GET", "/api/review-queue", null, 200).get("totalElements").asInt()).isZero();
        selected(client, List.of(id)); // Explicit visible selection does not require current review membership.
        Map<String, Object> reviewBody = settings(UUID.randomUUID().toString()); reviewBody.put("source", "review");
        client.call("POST", "/api/practice-sessions", reviewBody, 422);
        client.call("DELETE", "/api/history/" + okay.get("id").asText(), null, 200);
        JsonNode updated = client.call("PUT", "/api/questions/" + id, custom("수정된 현재 질문으로 답변을 다시 점검해 주세요.", 0L), 200);
        JsonNode item = client.call("GET", "/api/review-queue", null, 200).at("/items/0");
        assertThat(item.at("/question/prompt").asText()).isEqualTo(updated.get("prompt").asText());
        assertThat(item.get("previousQuestionPrompt").asText()).isEqualTo(question.get("prompt").asText());
        assertThat(item.get("lastAnswerText").asText()).isEqualTo("old-answer:0");
        assertThat(client.call("GET", "/api/dashboard", null, 200).get("reviewQuestionCount").asInt()).isEqualTo(1);
        JsonNode reviewSession = client.call("POST", "/api/practice-sessions", reviewBody, 201);
        assertThat(reviewSession.get("requestedCount").asInt()).isEqualTo(3);
        assertThat(reviewSession.get("questionCount").asInt()).isEqualTo(1);
        assertThat(reviewSession.at("/items/0/question/prompt").asText()).isEqualTo(updated.get("prompt").asText());
        assertThat(reviewSession.at("/items/0/answerText").asText()).isEmpty();
        client.call("DELETE", "/api/history/" + again.get("id").asText(), null, 200);
        assertThat(client.call("GET", "/api/dashboard", null, 200).get("reviewQuestionCount").asInt()).isZero();
        assertThat(client.call("POST", "/api/practice-sessions", reviewBody, 201).get("id")).isEqualTo(reviewSession.get("id"));
        Map<String, Object> empty = settings(UUID.randomUUID().toString()); empty.put("source", "review");
        client.call("POST", "/api/practice-sessions", empty, 422);
    }

    @Test void reviewQueueBreaksCompletionTiesWithinTheSameOwner() throws Exception {
        Client owner = new Client(); owner.register("review-ties@example.test");
        String id = owner.call("GET", "/api/questions?job=backend&type=technical&size=1", null, 200).at("/items/0/id").asText();
        JsonNode one = selected(owner, List.of(id)), two = selected(owner, List.of(id));
        saveRatings(owner, one, List.of("again"), List.of("answered"), "one");
        saveRatings(owner, two, List.of("confident"), List.of("answered"), "two");
        owner.call("POST", "/api/practice-sessions/" + one.get("id").asText() + "/complete", Map.of(), 200);
        owner.call("POST", "/api/practice-sessions/" + two.get("id").asText() + "/complete", Map.of(), 200);
        String first = one.get("id").asText(), second = two.get("id").asText();
        String winning = first.compareTo(second) > 0 ? first : second;
        String losing = winning.equals(first) ? second : first;
        java.sql.Timestamp tiedAt = java.sql.Timestamp.from(java.time.Instant.parse("2026-12-01T00:00:00Z"));
        jdbc.update("update room_practice_sessions set completed_at = ? where id in (?, ?)", tiedAt, first, second);
        jdbc.update("update room_practice_answers set self_rating = 'again' where session_id = ?", winning);
        jdbc.update("update room_practice_answers set self_rating = 'confident' where session_id = ?", losing);
        Client other = new Client(); other.register("review-ties-other@example.test");
        JsonNode theirs = selected(other, List.of(id));
        saveRatings(other, theirs, List.of("confident"), List.of("answered"), "other-newer");
        other.call("POST", "/api/practice-sessions/" + theirs.get("id").asText() + "/complete", Map.of(), 200);
        JsonNode queue = owner.call("GET", "/api/review-queue", null, 200);
        assertThat(queue.get("totalElements").asInt()).isEqualTo(1);
        assertThat(queue.at("/items/0/previousSessionId").asText()).isEqualTo(winning);
    }

    @Test void adoptedOwnersCheckEveryRequestFingerprintAndReplayDeterministically() throws Exception {
        Client account = new Client(); account.register("multi-owner-idempotency@example.test");
        String requestId = UUID.randomUUID().toString();
        Map<String, Object> originalBody = settings(requestId);
        JsonNode original = account.call("POST", "/api/practice-sessions", originalBody, 201);
        Map<String, Object> matchingBody = new LinkedHashMap<>(originalBody); matchingBody.put("mode", "free");
        Client guestB = new Client();
        JsonNode b = guestB.call("POST", "/api/practice-sessions", matchingBody, 201);
        guestB.login("multi-owner-idempotency@example.test", "한글암호123456!", 200);
        Client guestC = new Client();
        JsonNode c = guestC.call("POST", "/api/practice-sessions", matchingBody, 201);
        guestC.login("multi-owner-idempotency@example.test", "한글암호123456!", 200);
        assertThat(account.call("GET", "/api/history", null, 200).get("totalElements").asInt()).isEqualTo(3);
        jdbc.update("update room_practice_sessions set created_at = ? where id = ?",
                java.sql.Timestamp.from(java.time.Instant.parse("2020-01-01T00:00:00Z")), original.get("id").asText());
        jdbc.update("update room_practice_sessions set created_at = ? where id in (?, ?)",
                java.sql.Timestamp.from(java.time.Instant.parse("2021-01-01T00:00:00Z")), b.get("id").asText(), c.get("id").asText());
        // The two newest rows both match Y, but older A has X. Every conflicting payload must be detected.
        assertThat(account.call("POST", "/api/practice-sessions", matchingBody, 409).get("code").asText()).isEqualTo("REQUEST_ID_CONFLICT");
        account.call("POST", "/api/practice-sessions", originalBody, 409);

        account.call("DELETE", "/api/history/" + original.get("id").asText(), null, 200);
        // A conflicting row owned by somebody else must not participate in this account's check.
        Client stranger = new Client(); stranger.call("POST", "/api/practice-sessions", originalBody, 201);
        String expected = b.get("id").asText().compareTo(c.get("id").asText()) > 0 ? b.get("id").asText() : c.get("id").asText();
        assertThat(account.call("POST", "/api/practice-sessions", matchingBody, 201).get("id").asText()).isEqualTo(expected);
        assertThat(guestB.call("POST", "/api/practice-sessions", matchingBody, 201).get("id").asText()).isEqualTo(expected);
        assertThat(account.call("GET", "/api/history", null, 200).get("totalElements").asInt()).isEqualTo(2);
    }

    private Map<String, Object> selectedSettings(List<String> ids, String requestId) {
        Map<String, Object> body = settings(requestId);
        body.put("source", "selected"); body.put("questionIds", ids); body.put("questionCount", ids.size());
        return body;
    }
    private JsonNode selected(Client client, List<String> ids) throws Exception {
        return client.call("POST", "/api/practice-sessions", selectedSettings(ids, UUID.randomUUID().toString()), 201);
    }
    private void saveRatings(Client client, JsonNode session, List<String> ratings, List<String> statuses, String text) throws Exception {
        for (int i = 0; i < session.get("items").size(); i++) {
            JsonNode answer = session.get("items").get(i);
            Map<String, Object> body = new LinkedHashMap<>(answerBody(answer, text + ":" + i, statuses.get(i)));
            body.put("selfRating", ratings.get(i));
            client.call("PUT", "/api/practice-sessions/" + session.get("id").asText() + "/answers/" + answer.get("id").asText(), body, 200);
        }
    }

    private int rawStatus(Client client, String method, String path, Object body) throws Exception {
        var builder = MockMvcRequestBuilders.request(org.springframework.http.HttpMethod.valueOf(method), path)
                .cookie(client.cookie.get()).header(client.csrfHeader, client.token).contentType("application/json")
                .content(json.writeValueAsBytes(body));
        return mvc.perform(builder).andReturn().getResponse().getStatus();
    }
    private <T> List<T> race(Callable<T> first, Callable<T> second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2), start = new CountDownLatch(1);
        try {
            Future<T> one = executor.submit(() -> { ready.countDown(); start.await(); return first.call(); });
            Future<T> two = executor.submit(() -> { ready.countDown(); start.await(); return second.call(); });
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue(); start.countDown();
            return List.of(one.get(30, TimeUnit.SECONDS), two.get(30, TimeUnit.SECONDS));
        } finally { executor.shutdownNow(); }
    }
}

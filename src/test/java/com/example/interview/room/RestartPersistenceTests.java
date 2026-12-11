package com.example.interview.room;

import com.example.interview.InterviewApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.*;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import static org.assertj.core.api.Assertions.assertThat;

/** Two real web-server lifetimes, one file database and one browser cookie jar. */
class RestartPersistenceTests {
    @TempDir Path directory;
    final ObjectMapper json = new ObjectMapper();
    final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
    String token;
    String header;
    int port;

    @Test void answersAndAuthenticatedGuestAdoptionSurviveServerRestart() throws Exception {
        String url = "jdbc:h2:file:" + directory.resolve("persisted").toString().replace('\\', '/')
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH";
        String sessionId, answerId, audioPath;
        byte[] audio = Arrays.copyOf(new byte[] {0x1a, 0x45, (byte) 0xdf, (byte) 0xa3}, 128);
        try (var app = start(url)) {
            port = app.getWebServer().getPort(); bootstrap();
            JsonNode created = call("POST", "/api/practice-sessions", Map.of("jobId", "backend", "type", "mixed",
                    "difficulty", "all", "questionCount", 3, "readSeconds", 0, "answerSeconds", 60,
                    "mode", "free", "source", "all", "requestId", UUID.randomUUID().toString()), 201);
            sessionId = created.get("id").asText();
            JsonNode answer = created.at("/items/0");
            answerId = answer.get("id").asText();
            String answerPath = "/api/practice-sessions/" + sessionId + "/answers/" + answerId;
            audioPath = answerPath + "/recording/" + UUID.randomUUID();
            var upload = HttpRequest.newBuilder(URI.create("http://localhost:" + port + audioPath + "?revision=0&durationMs=1500"))
                    .header(header, token).header("Content-Type", "audio/webm")
                    .PUT(HttpRequest.BodyPublishers.ofByteArray(audio)).build();
            assertThat(client.send(upload, HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(200);
            call("PUT", answerPath,
                    Map.of("answerText", "재시작 뒤에도 유지할 답변", "selfRating", "again", "elapsedSeconds", 47,
                           "status", "answered", "version", answer.get("version").asLong()), 200);
            call("POST", "/api/auth/register", Map.of("name", "재시작 확인", "email", "restart@example.test", "password", "재시작암호123!"), 201);
            bootstrap();
        }
        try (var app = start(url)) {
            port = app.getWebServer().getPort();
            JsonNode user = bootstrap();
            assertThat(user.at("/user/email").asText()).isEqualTo("restart@example.test");
            JsonNode restored = call("GET", "/api/practice-sessions/" + sessionId, null, 200);
            assertThat(restored.at("/items/0/answerText").asText()).isEqualTo("재시작 뒤에도 유지할 답변");
            assertThat(restored.at("/items/0/elapsedSeconds").asInt()).isEqualTo(47);
            assertThat(restored.get("ownerKind").asText()).isEqualTo("account");
            assertThat(restored.at("/recordings/" + answerId + "/clip/durationMs").asInt()).isEqualTo(1500);
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + audioPath)).GET().build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).isEqualTo(audio);
            assertThat(call("GET", "/api/history", null, 200).get("totalElements").asLong()).isEqualTo(1);
        }
    }
    private ServletWebServerApplicationContext start(String url) {
        return (ServletWebServerApplicationContext) new SpringApplicationBuilder(InterviewApplication.class).run(
                "--spring.profiles.active=test", "--server.port=0", "--spring.datasource.url=" + url,
                "--spring.datasource.username=sa", "--spring.datasource.password=", "--logging.level.root=WARN");
    }
    private JsonNode bootstrap() throws Exception {
        JsonNode value = call("GET", "/api/bootstrap", null, 200);
        token = value.at("/csrf/token").asText(); header = value.at("/csrf/headerName").asText();
        return value;
    }
    private JsonNode call(String method, String path, Object body, int status) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).header("Accept", "application/json");
        if (!method.equals("GET")) request.header(header, token);
        if (body == null) request.method(method, HttpRequest.BodyPublishers.noBody());
        else request.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body)));
        var result = client.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(result.statusCode()).as("%s %s", method, path).isEqualTo(status);
        return json.readTree(result.body());
    }
}

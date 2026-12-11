package com.example.interview.room;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.*;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.web.filter.OncePerRequestFilter;

/** Bound JSON before Jackson allocates a full request; do not log request bodies. */
final class RequestSizeFilter extends OncePerRequestFilter {
    // Allow the documented maxima even when all Korean text is sent as JSON Unicode escapes.
    private static final int LIMIT = 262144;
    private static final String UUID_PATH = "[0-9a-fA-F-]{36}";
    private static final Pattern RECORDING_PATH = Pattern.compile("/api/practice-sessions/" + UUID_PATH
            + "/answers/" + UUID_PATH + "/recording/" + UUID_PATH);
    private final ObjectMapper json;
    RequestSizeFilter(ObjectMapper json) { this.json = json; }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!request.getRequestURI().startsWith("/api/")) { chain.doFilter(request, response); return; }
        String type = request.getContentType();
        boolean audio = "PUT".equals(request.getMethod()) && RECORDING_PATH.matcher(request.getRequestURI()).matches()
                && type != null && type.toLowerCase(Locale.ROOT).startsWith("audio/");
        if (request.getContentLengthLong() > (audio ? RecordingStore.MAX_BYTES : LIMIT)) {
            tooLarge(response); return;
        }
        if (type == null || !type.toLowerCase(Locale.ROOT).contains("application/json")) {
            chain.doFilter(request, response); return;
        }
        byte[] body = request.getInputStream().readNBytes(LIMIT + 1);
        if (body.length > LIMIT) { tooLarge(response); return; }
        chain.doFilter(new HttpServletRequestWrapper(request) {
            @Override public ServletInputStream getInputStream() {
                ByteArrayInputStream stream = new ByteArrayInputStream(body);
                return new ServletInputStream() {
                    @Override public int read() { return stream.read(); }
                    @Override public boolean isFinished() { return stream.available() == 0; }
                    @Override public boolean isReady() { return true; }
                    @Override public void setReadListener(ReadListener listener) { throw new UnsupportedOperationException(); }
                };
            }
            @Override public BufferedReader getReader() { return new BufferedReader(new InputStreamReader(getInputStream(), java.nio.charset.StandardCharsets.UTF_8)); }
        }, response);
    }
    private void tooLarge(HttpServletResponse response) throws IOException {
        response.setStatus(413);
        response.setContentType("application/json;charset=UTF-8");
        json.writeValue(response.getOutputStream(), ApiErrors.body("REQUEST_TOO_LARGE", "요청이 너무 큽니다. 입력 분량을 줄여 주세요."));
    }
}

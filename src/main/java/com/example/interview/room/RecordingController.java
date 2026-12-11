package com.example.interview.room;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/practice-sessions/{sessionId}/answers/{answerId}/recording/{clipId}")
class RecordingController {
    private final IdentityService identity;
    private final PracticeService practice;

    RecordingController(IdentityService identity, PracticeService practice) {
        this.identity = identity;
        this.practice = practice;
    }

    @PutMapping(consumes = {"audio/webm", "audio/mp4", "audio/ogg"})
    Api.RecordingState save(@PathVariable UUID sessionId, @PathVariable UUID answerId, @PathVariable UUID clipId,
            @RequestParam long revision, @RequestParam int durationMs, @RequestHeader(HttpHeaders.CONTENT_TYPE) MediaType type,
            HttpServletRequest request) throws IOException {
        if (revision < 0) throw ApiException.invalid("revision", "녹음 저장 상태를 다시 확인해 주세요.");
        if (durationMs < 1 || durationMs > RecordingStore.MAX_DURATION_MS) {
            throw ApiException.invalid("durationMs", "녹음은 질문당 최대 2분까지 저장할 수 있습니다.");
        }
        byte[] bytes = request.getInputStream().readNBytes(RecordingStore.MAX_BYTES + 1);
        if (bytes.length > RecordingStore.MAX_BYTES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "RECORDING_TOO_LARGE", "녹음 파일은 2 MiB까지 저장할 수 있어요.");
        }
        String mediaType = type.getType() + "/" + type.getSubtype();
        if (!hasAudioContainer(mediaType, bytes)) {
            throw ApiException.invalid("audio", "녹음 파일을 읽을 수 없어요. 다시 녹음해 주세요.");
        }
        var clip = new Api.RecordingClip(clipId.toString(), mediaType, durationMs, bytes.length);
        return practice.saveRecording(identity.actor(request), sessionId.toString(), answerId.toString(), revision, clip, bytes);
    }

    @GetMapping
    ResponseEntity<Resource> play(@PathVariable UUID sessionId, @PathVariable UUID answerId, @PathVariable UUID clipId,
            HttpServletRequest request) {
        var audio = practice.recording(identity.actor(request), sessionId.toString(), answerId.toString(), clipId.toString());
        // A Resource response enables range requests from the media element.
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.VARY, HttpHeaders.COOKIE)
                .contentType(MediaType.parseMediaType(audio.mediaType()))
                .body(new ByteArrayResource(audio.bytes()));
    }

    @DeleteMapping
    Api.RecordingState delete(@PathVariable UUID sessionId, @PathVariable UUID answerId, @PathVariable UUID clipId,
            HttpServletRequest request) {
        return practice.removeRecording(identity.actor(request), sessionId.toString(), answerId.toString(), clipId.toString());
    }

    private static boolean hasAudioContainer(String type, byte[] bytes) {
        if (bytes.length < 32) return false;
        return switch (type) {
            case "audio/webm" -> Arrays.equals(bytes, 0, 4, new byte[] {0x1a, 0x45, (byte) 0xdf, (byte) 0xa3}, 0, 4);
            case "audio/mp4" -> startsWith(bytes, 4, "ftyp");
            case "audio/ogg" -> startsWith(bytes, 0, "OggS");
            default -> false;
        };
    }

    private static boolean startsWith(byte[] bytes, int offset, String marker) {
        byte[] fileType = marker.getBytes(StandardCharsets.US_ASCII);
        return Arrays.equals(bytes, offset, offset + fileType.length, fileType, 0, fileType.length);
    }
}

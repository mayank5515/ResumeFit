package com.resumefit.export;

import com.resumefit.export.ExportService.ExportedFile;
import com.resumefit.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** File downloads: {@code ?format=docx} (default) or {@code ?format=pdf}. */
@RestController
@RequiredArgsConstructor
public class ExportController {

    private final ExportService exportService;
    private final CurrentUser currentUser;

    @GetMapping("/api/versions/{id}/export")
    public ResponseEntity<byte[]> exportVersion(@PathVariable Long id, @RequestParam(required = false) String format) {
        return download(exportService.exportVersion(currentUser.id(), id, ExportFormat.parse(format)));
    }

    @GetMapping("/api/resumes/{id}/export")
    public ResponseEntity<byte[]> exportResume(@PathVariable Long id, @RequestParam(required = false) String format) {
        return download(exportService.exportResume(currentUser.id(), id, ExportFormat.parse(format)));
    }

    private static ResponseEntity<byte[]> download(ExportedFile f) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(f.mediaType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        // File names are ASCII-only by construction, so a plain filename="…" works everywhere.
                        ContentDisposition.attachment().filename(f.fileName()).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(f.bytes());
    }
}

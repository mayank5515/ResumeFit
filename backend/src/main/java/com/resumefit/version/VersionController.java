package com.resumefit.version;

import com.resumefit.security.CurrentUser;
import com.resumefit.version.VersionDtos.CreateVersionRequest;
import com.resumefit.version.VersionDtos.DiffResponse;
import com.resumefit.version.VersionDtos.VersionDetail;
import com.resumefit.version.VersionDtos.VersionSummary;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/versions")
@RequiredArgsConstructor
public class VersionController {

    private final VersionService versionService;
    private final CurrentUser currentUser;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VersionDetail create(@Valid @RequestBody CreateVersionRequest request) {
        return versionService.create(currentUser.id(), request);
    }

    @GetMapping
    public List<VersionSummary> list(@RequestParam(required = false) Long resumeId,
                                     @RequestParam(required = false) Long jdId) {
        return versionService.list(currentUser.id(), resumeId, jdId);
    }

    /** {@code ?from=original:5&to=12}: each side is a version id or {@code original:<resumeId>}. */
    @GetMapping("/diff")
    public DiffResponse diff(@RequestParam String from, @RequestParam String to) {
        return versionService.diff(currentUser.id(), from, to);
    }

    @GetMapping("/{id}")
    public VersionDetail get(@PathVariable Long id) {
        return versionService.get(currentUser.id(), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        versionService.delete(currentUser.id(), id);
    }
}

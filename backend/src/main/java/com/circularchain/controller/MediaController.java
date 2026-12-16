package com.circularchain.controller;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.entity.MediaRecord;
import com.circularchain.repository.MediaRecordRepository;
import com.circularchain.service.MediaUrlService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Private image access.
 *
 * <p>There is no public {@code /uploads} route. A caller must present a signed
 * URL that the application issued to an already-authorised user. A lot-bound
 * signature covers the exact path, the owning lot and an expiry time. A preview
 * signature covers the exact path, the uploader account and an expiry time,
 * and only works while the photo is not attached to a lot. A photo that is not
 * attached to the requested lot, is not owned by the preview caller, has been
 * deleted, or whose link has expired is never served.</p>
 */
@RestController
@RequestMapping("/api/media")
public class MediaController {

    private final MediaUrlService mediaUrlService;
    private final MediaRecordRepository mediaRecordRepository;
    private final CircularChainProperties properties;

    public MediaController(MediaUrlService mediaUrlService,
                           MediaRecordRepository mediaRecordRepository,
                           CircularChainProperties properties) {
        this.mediaUrlService = mediaUrlService;
        this.mediaRecordRepository = mediaRecordRepository;
        this.properties = properties;
    }

    @GetMapping
    public ResponseEntity<Resource> read(@RequestParam("p") String path,
                                         @RequestParam(value = "l", required = false) Long lotId,
                                         @RequestParam(value = "u", required = false) Long ownerAccountId,
                                         @RequestParam("e") long expiry,
                                         @RequestParam("s") String signature) {
        // Exactly one binding: a lot-bound URL or an owner-bound preview URL.
        if ((lotId == null) == (ownerAccountId == null)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        boolean preview = lotId == null;
        boolean valid = preview
                ? mediaUrlService.verifyPreview(path, ownerAccountId, expiry, signature)
                : mediaUrlService.verify(path, lotId, expiry, signature);
        if (!valid) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        Optional<MediaRecord> record = mediaRecordRepository.findByStoragePath(path);
        if (record.isPresent()) {
            MediaRecord media = record.get();
            if (media.isDeleted()) {
                return ResponseEntity.notFound().build();
            }
            if (preview) {
                // A preview is for the uploader only, and only before the photo
                // is attached to a lot. After attachment only the lot-bound URL works.
                if (media.getLotId() != null || !ownerAccountId.equals(media.getOwnerAccountId())) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
                }
            } else if (media.getLotId() != null && !media.getLotId().equals(lotId)) {
                // Defence in depth: the signature already binds the lot, and the
                // record must agree with it.
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
        } else if (preview) {
            return ResponseEntity.notFound().build();
        }

        Path root = Path.of(properties.getStorage().getDirectory()).toAbsolutePath().normalize();
        Path target = root.resolve(path).normalize();
        if (!target.startsWith(root) || !Files.isRegularFile(target)) {
            return ResponseEntity.notFound().build();
        }

        String lower = path.toLowerCase(Locale.ROOT);
        MediaType type = lower.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok()
                .contentType(type)
                .cacheControl(CacheControl.maxAge(5, TimeUnit.MINUTES).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(new FileSystemResource(target));
    }
}

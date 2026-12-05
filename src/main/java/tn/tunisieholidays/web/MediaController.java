package tn.tunisieholidays.web;

import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import tn.tunisieholidays.service.MediaStorage;

import java.util.concurrent.TimeUnit;

/**
 * Diffusion publique des images téléversées par les partenaires.
 */
@RestController
@RequiredArgsConstructor
public class MediaController {

    private final MediaStorage storage;

    @GetMapping("/api/media/{name}")
    public ResponseEntity<Resource> get(@PathVariable String name) {
        return storage.resolve(name)
                .<ResponseEntity<Resource>>map(path -> ResponseEntity.ok()
                        .cacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).cachePublic().immutable())
                        .contentType(name.endsWith(".png") ? MediaType.IMAGE_PNG
                                : name.endsWith(".webp") ? MediaType.parseMediaType("image/webp") : MediaType.IMAGE_JPEG)
                        .body(new FileSystemResource(path)))
                .orElse(ResponseEntity.notFound().build());
    }
}

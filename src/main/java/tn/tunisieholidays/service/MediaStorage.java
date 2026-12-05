package tn.tunisieholidays.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import tn.tunisieholidays.common.ApiException;
import tn.tunisieholidays.config.AppProperties;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Stockage des images téléversées par les partenaires sur le disque du serveur, servies sous {@code /api/media/}.
 * Seuls les formats JPEG, PNG et WebP sont acceptés, reconnus par leur signature binaire et non par leur extension.
 */
@Slf4j
@Service
public class MediaStorage {

    public static final String URL_PREFIX = "/api/media/";
    private static final Pattern NAME = Pattern.compile("^[a-f0-9-]{36}\\.(jpg|png|webp)$");
    private static final long DEFAULT_MAX_BYTES = 8L * 1024 * 1024;

    private final Path dir;
    private final long maxBytes;

    public MediaStorage(AppProperties properties) {
        AppProperties.Media media = properties.media();
        this.dir = Path.of(media == null || media.dir() == null || media.dir().isBlank() ? "./data/media" : media.dir())
                .toAbsolutePath().normalize();
        this.maxBytes = media == null || media.maxBytes() <= 0 ? DEFAULT_MAX_BYTES : media.maxBytes();
    }

    /**
     * Enregistre une image et renvoie son URL publique.
     */
    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Aucun fichier reçu");
        }
        if (file.getSize() > maxBytes) {
            throw ApiException.badRequest("Image trop lourde (" + (maxBytes / 1024 / 1024) + " Mo maximum)");
        }
        try {
            byte[] head = new byte[12];
            int read;
            try (InputStream in = file.getInputStream()) {
                read = in.readNBytes(head, 0, head.length);
            }
            String ext = detect(head, read)
                    .orElseThrow(() -> ApiException.badRequest("Format non pris en charge : utilisez JPEG, PNG ou WebP"));
            Files.createDirectories(dir);
            String name = UUID.randomUUID() + "." + ext;
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
            return URL_PREFIX + name;
        } catch (IOException ex) {
            log.error("Enregistrement de l'image impossible : {}", ex.getMessage());
            throw ApiException.badRequest("Enregistrement de l'image impossible");
        }
    }

    /**
     * Supprime le fichier d'une image téléversée ; les URL externes sont ignorées.
     */
    public void delete(String url) {
        resolve(url).ifPresent(path -> {
            try {
                Files.deleteIfExists(path);
            } catch (IOException ex) {
                log.warn("Suppression de {} impossible : {}", path, ex.getMessage());
            }
        });
    }

    /**
     * Chemin d'un fichier stocké, à partir de son nom ou de son URL publique.
     */
    public Optional<Path> resolve(String nameOrUrl) {
        if (nameOrUrl == null) {
            return Optional.empty();
        }
        String name = nameOrUrl.startsWith(URL_PREFIX) ? nameOrUrl.substring(URL_PREFIX.length()) : nameOrUrl;
        if (!NAME.matcher(name).matches()) {
            return Optional.empty();
        }
        Path path = dir.resolve(name).normalize();
        return path.startsWith(dir) && Files.isRegularFile(path) ? Optional.of(path) : Optional.empty();
    }

    private static Optional<String> detect(byte[] b, int len) {
        if (len >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return Optional.of("jpg");
        }
        if (len >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return Optional.of("png");
        }
        if (len >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return Optional.of("webp");
        }
        return Optional.empty();
    }
}

package ma.eventnear.service;

import ma.eventnear.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

@Service
public class FileStorageService {

    private static final long MAX_FILE_SIZE = 5L * 1024 * 1024;
    private static final Map<String, String> ALLOWED_TYPES = Map.of(
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp"
    );

    private final Path uploadRoot;

    public FileStorageService(@Value("${app.upload.dir:uploads}") String uploadDir) {
        this.uploadRoot = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    public StoredFile storeServiceImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Le fichier image est vide");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "L'image dépasse la taille maximale autorisée (5 Mo)");
        }

        String contentType = file.getContentType();
        String extension = contentType != null ? ALLOWED_TYPES.get(contentType.toLowerCase()) : null;
        if (extension == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Format non supporté. Formats acceptés : JPEG, PNG, WEBP");
        }

        String fileName = UUID.randomUUID() + extension;
        Path targetDir = uploadRoot.resolve("services");
        Path targetFile = targetDir.resolve(fileName).normalize();

        try {
            Files.createDirectories(targetDir);
            Files.write(targetFile, file.getBytes());
            return new StoredFile("/uploads/services/" + fileName, "services/" + fileName);
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Impossible d'enregistrer l'image");
        }
    }

    public void deleteIfExists(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            return;
        }
        Path target = uploadRoot.resolve(storageKey).normalize();
        if (target.startsWith(uploadRoot)) {
            try {
                Files.deleteIfExists(target);
            } catch (IOException ignored) {
            }
        }
    }

    public record StoredFile(String publicUrl, String storageKey) {}
}

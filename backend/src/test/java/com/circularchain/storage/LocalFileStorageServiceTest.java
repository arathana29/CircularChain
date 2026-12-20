package com.circularchain.storage;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.repository.MediaRecordRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves that the storage abstraction reads, checks and deletes only files
 * inside the configured storage root, so a cloud implementation can be swapped
 * in behind the same interface without changing callers.
 */
class LocalFileStorageServiceTest {

    @TempDir
    Path tempDir;

    private LocalFileStorageService service() {
        CircularChainProperties properties = new CircularChainProperties();
        properties.getStorage().setDirectory(tempDir.toString());
        return new LocalFileStorageService(properties, Mockito.mock(MediaRecordRepository.class));
    }

    private Path write(String relativePath) throws Exception {
        Path file = tempDir.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "image-bytes", StandardCharsets.UTF_8);
        return file;
    }

    @Test
    void readsAndReportsAnExistingFileInsideTheRoot() throws Exception {
        write("lots/2026/12/abc.jpg");
        LocalFileStorageService service = service();

        assertThat(service.exists("lots/2026/12/abc.jpg")).isTrue();
        assertThat(new String(service.read("lots/2026/12/abc.jpg"), StandardCharsets.UTF_8))
                .isEqualTo("image-bytes");
    }

    @Test
    void returnsNullForMissingFilesAndUnsafePaths() throws Exception {
        write("lots/2026/12/abc.jpg");
        Path outside = tempDir.getParent().resolve("outside-" + System.nanoTime() + ".jpg");
        Files.writeString(outside, "secret");
        try {
            LocalFileStorageService service = service();
            assertThat(service.exists("lots/2026/12/missing.jpg")).isFalse();
            assertThat(service.read("lots/2026/12/missing.jpg")).isNull();
            String traversal = "../" + outside.getFileName();
            assertThat(service.exists(traversal)).isFalse();
            assertThat(service.read(traversal)).isNull();
            assertThat(service.exists("")).isFalse();
            assertThat(service.read(null)).isNull();
        } finally {
            Files.deleteIfExists(outside);
        }
    }

    @Test
    void deletesOnlyInsideTheRootAndIgnoresMissingFiles() throws Exception {
        Path inside = write("lots/2026/12/abc.jpg");
        Path outside = tempDir.getParent().resolve("keep-" + System.nanoTime() + ".jpg");
        Files.writeString(outside, "keep");
        try {
            LocalFileStorageService service = service();
            service.delete("lots/2026/12/abc.jpg");
            assertThat(Files.exists(inside)).isFalse();

            service.delete("../" + outside.getFileName());
            assertThat(Files.exists(outside)).isTrue();

            service.delete("lots/2026/12/never-existed.jpg");
            service.delete(null);
        } finally {
            Files.deleteIfExists(outside);
        }
    }
}

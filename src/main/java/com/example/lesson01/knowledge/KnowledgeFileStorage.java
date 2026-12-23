package com.example.lesson01.knowledge;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
public class KnowledgeFileStorage {
    private static final long MAX_FILE_SIZE = 20L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "md", "markdown", "txt", "docx");

    private final Path root;

    public KnowledgeFileStorage(KnowledgeProperties properties) {
        this.root = Path.of(properties.storagePath()).toAbsolutePath().normalize();
    }

    public UploadCandidate inspect(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请选择要上传的文档");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("文档不能超过 20 MB");
        }

        String originalName = file.getOriginalFilename();
        String fileName = originalName == null ? "document" : Path.of(originalName).getFileName().toString();
        String extension = extension(fileName);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException("仅支持 PDF、Markdown、TXT 和 DOCX 文档");
        }
        try (InputStream input = file.getInputStream()) {
            return new UploadCandidate(
                    fileName,
                    extension,
                    file.getContentType(),
                    file.getSize(),
                    sha256(input)
            );
        }
        catch (IOException error) {
            throw new IllegalStateException("无法读取上传文档", error);
        }
    }

    public Path store(long knowledgeBaseId, MultipartFile file, UploadCandidate candidate) {
        try {
            Path directory = root.resolve(Long.toString(knowledgeBaseId));
            Files.createDirectories(directory);
            Path target = directory.resolve(UUID.randomUUID() + "." + candidate.extension()).normalize();
            if (!target.startsWith(root)) {
                throw new IllegalArgumentException("文档存储路径不正确");
            }
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return target;
        }
        catch (IOException error) {
            throw new IllegalStateException("文档保存失败", error);
        }
    }

    public void delete(Path path) {
        try {
            Files.deleteIfExists(path);
        }
        catch (IOException error) {
            throw new IllegalStateException("文档文件删除失败", error);
        }
    }

    public List<Path> listStoredFilesOlderThan(Instant cutoff) {
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        try (var paths = Files.walk(root)) {
            return paths
                    .filter(Files::isRegularFile)
                    .filter(path -> {
                        try {
                            return Files.getLastModifiedTime(path).toInstant().isBefore(cutoff);
                        }
                        catch (IOException error) {
                            return false;
                        }
                    })
                    .map(path -> path.toAbsolutePath().normalize())
                    .toList();
        }
        catch (IOException error) {
            throw new IllegalStateException("扫描知识文档存储目录失败", error);
        }
    }

    private String extension(String fileName) {
        int separator = fileName.lastIndexOf('.');
        return separator < 0 ? "" : fileName.substring(separator + 1).toLowerCase(Locale.ROOT);
    }

    private String sha256(InputStream input) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        }
        catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("当前环境不支持 SHA-256", error);
        }
    }

    public record UploadCandidate(
            String fileName,
            String extension,
            String contentType,
            long sizeBytes,
            String checksum
    ) {
    }
}

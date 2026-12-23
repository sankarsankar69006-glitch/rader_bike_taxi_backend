
package com.example.project.controller;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;

import org.springframework.core.io.Resource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.example.project.entity.UserDocument;
import com.example.project.repository.DocumentRepository;

@RestController
@RequestMapping("/api/admin/captain")
public class DocumentPreviewController {

    private final DocumentRepository documentRepository;

    public DocumentPreviewController(
            DocumentRepository documentRepository) {
        this.documentRepository = documentRepository;
    }

    @GetMapping("/{userId}/documents/{documentId}/{type}")
    public ResponseEntity<Resource> viewDocument(
            @PathVariable Long userId,
            @PathVariable Long documentId,
            @PathVariable String type) throws IOException {

        Optional<UserDocument> optionalDocument =
                documentRepository.findById(documentId);

        if (optionalDocument.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        UserDocument document = optionalDocument.get();

        if (!document.getUserId().equals(userId)) {
            return ResponseEntity.notFound().build();
        }

        String filePath = switch (type.toLowerCase()) {
            case "rc" -> document.getRcPath();
            case "licence" -> document.getLicencePath();
            case "insurance" -> document.getInsurancePath();
            case "profile" -> document.getProfilePath();
            case "bike" -> document.getBikePath();
            default -> null;
        };

        if (filePath == null || filePath.isBlank()) {
            return ResponseEntity.notFound().build();
        }

        Path uploadRoot = Paths.get("rader-private-uploads")
                .toAbsolutePath().normalize();

        Path actualPath = Paths.get(filePath)
                .toAbsolutePath().normalize();

        if (!actualPath.startsWith(uploadRoot)
                || !Files.isRegularFile(actualPath)) {
            return ResponseEntity.notFound().build();
        }

        Resource resource = new FileSystemResource(actualPath);

        String contentType = Files.probeContentType(actualPath);

        if (contentType == null) {
            contentType = "application/octet-stream";
        }

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(
                    HttpHeaders.CONTENT_DISPOSITION,
                    ContentDisposition.inline()
                        .filename(actualPath.getFileName().toString())
                        .build()
                        .toString()
                )
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(resource);
    }
}

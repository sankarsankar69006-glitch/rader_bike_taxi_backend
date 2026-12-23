
package com.example.project.controller;

import java.io.IOException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.example.project.entity.User;
import com.example.project.entity.UserDocument;
import com.example.project.repository.UserRepository;
import com.example.project.service.DocumentService;
import com.example.project.service.EmailService;

@RestController
@RequestMapping("/api/documents")

public class DocumentController {

    private final DocumentService documentService;
    private final UserRepository userRepository;
    private final EmailService emailService;

    private final Path uploadDirectory =
            Paths.get("rader-private-uploads");

    public DocumentController(
            DocumentService documentService,
            UserRepository userRepository,
            EmailService emailService) {

        this.documentService = documentService;
        this.userRepository = userRepository;
        this.emailService = emailService;
    }

    @PostMapping(value = "/upload", consumes = "multipart/form-data")
    public ResponseEntity<?> uploadDocuments(
            @RequestParam Long userId,
            @AuthenticationPrincipal UserDetails principal,
            @RequestParam(required = false) MultipartFile rc,
            @RequestParam(required = false) MultipartFile licence,
            @RequestParam(required = false) MultipartFile insurance,
            @RequestParam(required = false) MultipartFile profile,
            @RequestParam(required = false) MultipartFile bike) {

        List<Path> newFiles = new ArrayList<>();

        try {
            User user = userRepository.findById(userId)
                    .orElseThrow(() ->
                            new RuntimeException("Captain not found!"));
            if (principal == null || !principal.getUsername().equals(user.getEmail())
                    || !"CAPTAIN".equals(user.getRole())) {
                return ResponseEntity.status(403).body(Map.of("error", "You can upload documents only for your own captain account."));
            }

            UserDocument document = documentService
                    .getLatestDocumentByUserId(userId)
                    .orElse(null);

            boolean firstUpload = document == null;
            boolean resubmission = "REJECTED".equals(user.getVerificationStatus());

            // First upload requires all five documents
            if (firstUpload &&
                    (isEmpty(rc) ||
                     isEmpty(licence) ||
                     isEmpty(insurance) ||
                     isEmpty(profile) ||
                     isEmpty(bike))) {

                throw new RuntimeException(
                        "Please upload all five documents!");
            }

            System.out.println("userId: " + userId);
            System.out.println("profile: " + (profile == null ? "NULL" : profile.getOriginalFilename()));
            // At least one document is required
            if (isEmpty(rc) &&
                    isEmpty(licence) &&
                    isEmpty(insurance) &&
                    isEmpty(profile) &&
                    isEmpty(bike)) {

                throw new RuntimeException(
                        "Please select at least one document!");
            }

            // Validate supplied files
            validateFile(rc, false);
            validateFile(licence, false);
            validateFile(insurance, false);
            validateFile(profile, true);
            validateFile(bike, true);

            if (firstUpload) {
                document = new UserDocument();
                document.setUserId(userId);
            }

            // Store old paths
            String oldRc = document.getRcPath();
            String oldLicence = document.getLicencePath();
            String oldInsurance = document.getInsurancePath();
            String oldProfile = document.getProfilePath();
            String oldBike = document.getBikePath();

            // Track which documents are being replaced
            boolean replaceRc = !isEmpty(rc);
            boolean replaceLicence = !isEmpty(licence);
            boolean replaceInsurance = !isEmpty(insurance);
            boolean replaceProfile = !isEmpty(profile);
            boolean replaceBike = !isEmpty(bike);

            // Save only selected new files
            if (replaceRc) {
                document.setRcPath(
                        saveFile(rc, userId, newFiles));
            }

            if (replaceLicence) {
                document.setLicencePath(
                        saveFile(licence, userId, newFiles));
            }

            if (replaceInsurance) {
                document.setInsurancePath(
                        saveFile(insurance, userId, newFiles));
            }

            if (replaceProfile) {
                document.setProfilePath(
                        saveFile(profile, userId, newFiles));
            }

            if (replaceBike) {
                document.setBikePath(
                        saveFile(bike, userId, newFiles));
            }

            document.setStatus("PENDING");

            // Update existing record or create first record
            UserDocument saved =
                    documentService.saveDocuments(document);
            user.setVerificationStatus("PENDING");
            user.setRejectionReason(null);
            userRepository.save(user);

            // Delete only the replaced old files
            if (replaceRc) {
                deleteOldFile(oldRc, userId);
            }

            if (replaceLicence) {
                deleteOldFile(oldLicence, userId);
            }

            if (replaceInsurance) {
                deleteOldFile(oldInsurance, userId);
            }

            if (replaceProfile) {
                deleteOldFile(oldProfile, userId);
            }

            if (replaceBike) {
                deleteOldFile(oldBike, userId);
            }

            // Send email only for first submission
            if (firstUpload || resubmission) {
                try {
                    emailService.sendCaptainRegistrationNotification(
                            user.getFullName(),
                            user.getEmail(),
                            user.getId()
                    );
                } catch (Exception e) {
                    System.err.println(
                            "Admin email notification failed: "
                                    + e.getMessage());
                }
            }

            return ResponseEntity.ok(Map.of(
                    "message", "Documents uploaded successfully!",
                    "documentId", saved.getId(),
                    "status", saved.getStatus()
            ));

        } catch (Exception e) {

            // Cleanup newly saved files if operation fails
            for (Path file : newFiles) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException cleanupError) {
                    System.err.println(
                            "File cleanup failed: "
                                    + cleanupError.getMessage());
                }
            }

            return ResponseEntity.badRequest()
                    .body(Map.of(
                            "error",
                            e.getMessage() == null
                                    ? "Document upload failed!"
                                    : e.getMessage()
                    ));
        }
    }

    private boolean isEmpty(MultipartFile file) {
        return file == null || file.isEmpty();
    }

    private void validateFile(
            MultipartFile file,
            boolean imageOnly) {

        if (isEmpty(file)) {
            return;
        }

        if (file.getSize() > 5 * 1024 * 1024) {
            throw new RuntimeException(
                    "File size must be below 5 MB!");
        }

        String contentType = file.getContentType();

        boolean validImage =
                "image/jpeg".equals(contentType) ||
                "image/png".equals(contentType);

        boolean validPdf =
                "application/pdf".equals(contentType);

        if (imageOnly ? !validImage : !(validImage || validPdf)) {
            throw new RuntimeException("Invalid file format!");
        }
    }

    private String saveFile(
            MultipartFile file,
            Long userId,
            List<Path> newFiles) throws IOException {

        String contentType = file.getContentType();

        String extension =
                "image/png".equals(contentType) ? ".png" :
                "image/jpeg".equals(contentType) ? ".jpg" :
                ".pdf";

        Path captainFolder =
                uploadDirectory.resolve(String.valueOf(userId));

        Files.createDirectories(captainFolder);

        String fileName = UUID.randomUUID() + extension;

        Path destination = captainFolder.resolve(fileName);

        Files.copy(file.getInputStream(), destination);

        newFiles.add(destination);

        return destination.toString();
    }

    private void deleteOldFile(String oldPath, Long userId) {

        if (oldPath == null || oldPath.isBlank()) {
            return;
        }

        try {
            Path captainFolder = uploadDirectory
                    .resolve(String.valueOf(userId))
                    .toAbsolutePath()
                    .normalize();

            Path oldFile = Paths.get(oldPath)
                    .toAbsolutePath()
                    .normalize();

            if (oldFile.startsWith(captainFolder)) {
                Files.deleteIfExists(oldFile);
            }

        } catch (Exception e) {
            System.err.println(
                    "Old file deletion failed: " + e.getMessage());
        }
    }
}

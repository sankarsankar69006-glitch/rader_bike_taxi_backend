
package com.example.project.controller;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.example.project.entity.User;
import com.example.project.entity.UserDocument;
import com.example.project.repository.UserRepository;
import com.example.project.service.DocumentService;
import com.example.project.repository.CaptainLocationRepository;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final UserRepository userRepository;
    private final DocumentService documentService;
    private final CaptainLocationRepository locationRepository;

    public AdminController(
            UserRepository userRepository,
            DocumentService documentService,
            CaptainLocationRepository locationRepository) {

        this.userRepository = userRepository;
        this.documentService = documentService;
        this.locationRepository = locationRepository;
    }

    // ==========================================
    // ALL APPROVED CAPTAINS WHO ARE ON DUTY
    // ==========================================

    @GetMapping("/live-captains")
    public ResponseEntity<?> getLiveCaptains() {

        List<Map<String, Object>> result = new ArrayList<>();

        var locations = locationRepository.findByOnDutyTrue();

        for (var location : locations) {

            userRepository.findById(location.getUserId()).ifPresent(user -> {

                if ("CAPTAIN".equalsIgnoreCase(user.getRole())
                        && "APPROVED".equalsIgnoreCase(user.getVerificationStatus())) {

                    Map<String, Object> row = new HashMap<>();

                    row.put("id", user.getId());
                    row.put("fullName", user.getFullName());
                    row.put("mobileNumber", user.getMobileNumber());
                    row.put("latitude", location.getLatitude());
                    row.put("longitude", location.getLongitude());
                    row.put("updatedAt", location.getUpdatedAt());

                    result.add(row);
                }
            });
        }

        return ResponseEntity.ok(result);
    }

    // ==========================================
    // PENDING CAPTAINS
    // ==========================================

    @GetMapping("/pending-captains")
    public ResponseEntity<?> getPendingCaptains() {

        List<User> captains =
                userRepository.findByRoleAndVerificationStatus(
                        "CAPTAIN", "PENDING"
                );

        List<Map<String, Object>> result = new ArrayList<>();

        for (User user : captains) {

            Map<String, Object> captain = new HashMap<>();

            captain.put("id", user.getId());
            captain.put("fullName", user.getFullName());
            captain.put("email", user.getEmail());
            captain.put("mobileNumber", user.getMobileNumber());
            captain.put("verificationStatus", user.getVerificationStatus());

            result.add(captain);
        }

        return ResponseEntity.ok(result);
    }

    // ==========================================
    // CAPTAIN DOCUMENTS
    // ==========================================

    @GetMapping("/captain/{userId}/documents")
    public ResponseEntity<?> getCaptainDocuments(
            @PathVariable Long userId) {

        User captain = userRepository.findById(userId)
                .orElse(null);

        if (captain == null || !"CAPTAIN".equals(captain.getRole())) {
            return ResponseEntity.notFound().build();
        }

        List<UserDocument> documents =
                documentService.getDocumentsByUserId(userId);

        if (documents.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        List<Map<String, Object>> result = new ArrayList<>();

        for (UserDocument document : documents) {

            Map<String, Object> details = new HashMap<>();

            details.put("documentId", document.getId());
            details.put("userId", document.getUserId());
            details.put("rcPath", document.getRcPath());
            details.put("licencePath", document.getLicencePath());
            details.put("insurancePath", document.getInsurancePath());
            details.put("profilePath", document.getProfilePath());
            details.put("bikePath", document.getBikePath());
            details.put("status", document.getStatus());

            result.add(details);
        }

        return ResponseEntity.ok(result);
    }

    // ==========================================
    // APPROVE CAPTAIN
    // ==========================================

    @PutMapping("/captain/{userId}/approve")
    public ResponseEntity<?> approveCaptain(@PathVariable Long userId) {

        User captain = userRepository.findById(userId).orElse(null);

        if (captain == null || !"CAPTAIN".equals(captain.getRole())) {
            return ResponseEntity.notFound().build();
        }

        UserDocument submitted =
                documentService.getLatestDocumentByUserId(userId).orElse(null);

        if (submitted == null
                || submitted.getRcPath() == null
                || submitted.getLicencePath() == null
                || submitted.getInsurancePath() == null
                || submitted.getProfilePath() == null
                || submitted.getBikePath() == null) {

            return ResponseEntity.badRequest().body(
                    Map.of("error",
                            "All five captain documents must be uploaded before approval.")
            );
        }

        captain.setVerificationStatus("APPROVED");
        captain.setRejectionReason(null);

        userRepository.save(captain);

        return ResponseEntity.ok(
                Map.of("message", "Captain approved successfully!")
        );
    }

    // ==========================================
    // REJECT CAPTAIN
    // ==========================================

    @PutMapping("/captain/{userId}/reject")
    public ResponseEntity<?> rejectCaptain(
            @PathVariable Long userId,
            @RequestBody Map<String, String> request) {

        User captain = userRepository.findById(userId).orElse(null);

        if (captain == null || !"CAPTAIN".equals(captain.getRole())) {
            return ResponseEntity.notFound().build();
        }

        String reason = request.get("reason");

        if (reason == null || reason.isBlank()) {
            return ResponseEntity.badRequest().body(
                    Map.of("error", "Rejection reason is required!")
            );
        }

        captain.setVerificationStatus("REJECTED");
        captain.setRejectionReason(reason.trim());

        userRepository.save(captain);

        return ResponseEntity.ok(
                Map.of("message", "Captain rejected successfully!")
        );
    }
}

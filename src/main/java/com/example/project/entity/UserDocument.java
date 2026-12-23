
package com.example.project.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "user_documents")
public class UserDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;

    private String rcPath;

    private String licencePath;

    private String insurancePath;

    private String profilePath;

    private String bikePath;

    private String status = "PENDING";

    private LocalDateTime uploadedAt = LocalDateTime.now();

    public UserDocument() {
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getRcPath() {
        return rcPath;
    }

    public void setRcPath(String rcPath) {
        this.rcPath = rcPath;
    }

    public String getLicencePath() {
        return licencePath;
    }

    public void setLicencePath(String licencePath) {
        this.licencePath = licencePath;
    }

    public String getInsurancePath() {
        return insurancePath;
    }

    public void setInsurancePath(String insurancePath) {
        this.insurancePath = insurancePath;
    }

    public String getProfilePath() {
        return profilePath;
    }

    public void setProfilePath(String profilePath) {
        this.profilePath = profilePath;
    }

    public String getBikePath() {
        return bikePath;
    }

    public void setBikePath(String bikePath) {
        this.bikePath = bikePath;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getUploadedAt() {
        return uploadedAt;
    }
}

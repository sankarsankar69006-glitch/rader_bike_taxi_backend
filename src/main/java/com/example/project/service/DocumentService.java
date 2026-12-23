
package com.example.project.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.example.project.entity.UserDocument;
import com.example.project.repository.DocumentRepository;

@Service
public class DocumentService {

    private final DocumentRepository documentRepository;

    public DocumentService(DocumentRepository documentRepository) {
        this.documentRepository = documentRepository;
    }

    public UserDocument saveDocuments(UserDocument document) {

        UserDocument existing = documentRepository
                .findByUserId(document.getUserId())
                .orElse(new UserDocument());

        existing.setUserId(document.getUserId());

        if (document.getRcPath() != null) {
            existing.setRcPath(document.getRcPath());
        }

        if (document.getLicencePath() != null) {
            existing.setLicencePath(document.getLicencePath());
        }

        if (document.getInsurancePath() != null) {
            existing.setInsurancePath(document.getInsurancePath());
        }

        if (document.getProfilePath() != null) {
            existing.setProfilePath(document.getProfilePath());
        }

        if (document.getBikePath() != null) {
            existing.setBikePath(document.getBikePath());
        }

        existing.setStatus("PENDING");

        return documentRepository.save(existing);
    }

    public Optional<UserDocument> getLatestDocumentByUserId(Long userId) {
        return documentRepository.findByUserId(userId);
    }

    public List<UserDocument> getDocumentsByUserId(Long userId) {
        return documentRepository.findByUserId(userId)
                .map(List::of)
                .orElseGet(List::of);
    }
}

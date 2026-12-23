package com.example.project.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.project.entity.UserDocument;

public interface DocumentRepository extends JpaRepository<UserDocument, Long> {

    Optional<UserDocument> findByUserId(Long userId);

}
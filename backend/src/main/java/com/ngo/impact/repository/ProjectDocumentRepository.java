package com.ngo.impact.repository;

import com.ngo.impact.entity.ProjectDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProjectDocumentRepository extends JpaRepository<ProjectDocument, Long> {
    List<ProjectDocument> findAllByOrderByUpdatedAtDesc();
    List<ProjectDocument> findByConfidentialFalseOrderByUpdatedAtDesc();
}

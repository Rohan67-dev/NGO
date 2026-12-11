package com.ngo.impact.repository;

import com.ngo.impact.entity.TrainingResource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TrainingResourceRepository extends JpaRepository<TrainingResource, Long> {
    List<TrainingResource> findAllByOrderByUpdatedAtDesc();
}

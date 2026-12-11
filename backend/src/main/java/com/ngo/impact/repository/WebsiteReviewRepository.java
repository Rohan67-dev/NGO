package com.ngo.impact.repository;

import com.ngo.impact.entity.WebsiteReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WebsiteReviewRepository extends JpaRepository<WebsiteReview, Long> {
    List<WebsiteReview> findAllByOrderByUpdatedAtDesc();
}

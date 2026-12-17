package com.swasthyasetu.backend.repository;

import com.swasthyasetu.backend.SurveyEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SurveyRepository extends JpaRepository<SurveyEntity, Long> {
    java.util.Optional<SurveyEntity> findByClientSubmissionId(String clientSubmissionId);
}
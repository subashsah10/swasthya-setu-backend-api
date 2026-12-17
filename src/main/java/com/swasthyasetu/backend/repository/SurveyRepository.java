package com.swasthyasetu.backend.repository;

import com.swasthyasetu.backend.SurveyEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface SurveyRepository extends JpaRepository<SurveyEntity, Long> {
    java.util.Optional<SurveyEntity> findByClientSubmissionId(String clientSubmissionId);

    @Query("""
            select distinct s from SurveyEntity s left join fetch s.barriers b
            where s.schemaVersion = 2
              and s.neededCare = true
              and (s.reviewStatus = 'APPROVED' or s.reviewStatus is null)
              and (:from is null or s.createdAt >= :from)
              and (:to is null or s.createdAt <= :to)
              and (:includeDemo = true or coalesce(s.demoData, false) = false)
            """)
    List<SurveyEntity> findV2Surveys(
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("includeDemo") boolean includeDemo
    );
}
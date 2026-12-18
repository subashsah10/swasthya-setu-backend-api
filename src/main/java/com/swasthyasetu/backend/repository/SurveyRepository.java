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
              and (:includeDemo = true or coalesce(s.demoData, false) = false)
            """)
    List<SurveyEntity> findV2SurveysNoBounds(
            @Param("includeDemo") boolean includeDemo
    );

    @Query("""
            select distinct s from SurveyEntity s left join fetch s.barriers b
            where s.schemaVersion = 2
              and s.neededCare = true
              and (s.reviewStatus = 'APPROVED' or s.reviewStatus is null)
              and s.createdAt >= :from
              and (:includeDemo = true or coalesce(s.demoData, false) = false)
            """)
    List<SurveyEntity> findV2SurveysFrom(
            @Param("from") Instant from,
            @Param("includeDemo") boolean includeDemo
    );

    @Query("""
            select distinct s from SurveyEntity s left join fetch s.barriers b
            where s.schemaVersion = 2
              and s.neededCare = true
              and (s.reviewStatus = 'APPROVED' or s.reviewStatus is null)
              and s.createdAt <= :to
              and (:includeDemo = true or coalesce(s.demoData, false) = false)
            """)
    List<SurveyEntity> findV2SurveysTo(
            @Param("to") Instant to,
            @Param("includeDemo") boolean includeDemo
    );

    @Query("""
            select distinct s from SurveyEntity s left join fetch s.barriers b
            where s.schemaVersion = 2
              and s.neededCare = true
              and (s.reviewStatus = 'APPROVED' or s.reviewStatus is null)
              and s.createdAt >= :from
              and s.createdAt <= :to
              and (:includeDemo = true or coalesce(s.demoData, false) = false)
            """)
    List<SurveyEntity> findV2SurveysBounded(
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("includeDemo") boolean includeDemo
    );

    default List<SurveyEntity> findV2Surveys(
            Instant from,
            Instant to,
            boolean includeDemo
    ) {
        if (from == null && to == null) {
            return findV2SurveysNoBounds(includeDemo);
        }
        if (from != null && to == null) {
            return findV2SurveysFrom(from, includeDemo);
        }
        if (from == null) {
            return findV2SurveysTo(to, includeDemo);
        }
        return findV2SurveysBounded(from, to, includeDemo);
    }

    @Query("""
            select distinct s from SurveyEntity s
            left join fetch s.nearbyFacilities
            where s.schemaVersion = 2
              and s.reviewStatus = 'APPROVED'
              and (:includeDemo = true or coalesce(s.demoData, false) = false)
            """)
    List<SurveyEntity> findApprovedV2ForContextNoBounds(
            @Param("includeDemo") boolean includeDemo
    );

    @Query("""
            select distinct s from SurveyEntity s
            left join fetch s.nearbyFacilities
            where s.schemaVersion = 2
              and s.reviewStatus = 'APPROVED'
              and s.createdAt >= :from
              and (:includeDemo = true or coalesce(s.demoData, false) = false)
            """)
    List<SurveyEntity> findApprovedV2ForContextFrom(
            @Param("from") Instant from,
            @Param("includeDemo") boolean includeDemo
    );

    @Query("""
            select distinct s from SurveyEntity s
            left join fetch s.nearbyFacilities
            where s.schemaVersion = 2
              and s.reviewStatus = 'APPROVED'
              and s.createdAt <= :to
              and (:includeDemo = true or coalesce(s.demoData, false) = false)
            """)
    List<SurveyEntity> findApprovedV2ForContextTo(
            @Param("to") Instant to,
            @Param("includeDemo") boolean includeDemo
    );

    @Query("""
            select distinct s from SurveyEntity s
            left join fetch s.nearbyFacilities
            where s.schemaVersion = 2
              and s.reviewStatus = 'APPROVED'
              and s.createdAt >= :from
              and s.createdAt <= :to
              and (:includeDemo = true or coalesce(s.demoData, false) = false)
            """)
    List<SurveyEntity> findApprovedV2ForContextBounded(
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("includeDemo") boolean includeDemo
    );

    default List<SurveyEntity> findApprovedV2ForContext(
            Instant from,
            Instant to,
            boolean includeDemo
    ) {
        if (from == null && to == null) {
            return findApprovedV2ForContextNoBounds(includeDemo);
        }
        if (from != null && to == null) {
            return findApprovedV2ForContextFrom(from, includeDemo);
        }
        if (from == null) {
            return findApprovedV2ForContextTo(to, includeDemo);
        }
        return findApprovedV2ForContextBounded(from, to, includeDemo);
    }
}
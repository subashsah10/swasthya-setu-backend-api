package com.swasthyasetu.backend.repository;

import com.swasthyasetu.backend.CampOutcomeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CampOutcomeRepository extends JpaRepository<CampOutcomeEntity, Long> {
    Optional<CampOutcomeEntity> findByCampId(Long campId);

    boolean existsByCampId(Long campId);
}

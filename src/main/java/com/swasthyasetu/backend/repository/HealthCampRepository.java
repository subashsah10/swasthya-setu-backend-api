package com.swasthyasetu.backend.repository;

import com.swasthyasetu.backend.HealthCampEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface HealthCampRepository extends JpaRepository<HealthCampEntity, Long> {
}

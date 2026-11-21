package com.swasthyasetu.backend.repository;

import com.swasthyasetu.backend.HealthcareResourceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface HealthcareResourceRepository
        extends JpaRepository<HealthcareResourceEntity, Long> {
}

package com.swasthyasetu.backend.repository;

import com.swasthyasetu.backend.LocalityEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface LocalityRepository extends JpaRepository<LocalityEntity, Long> {
    Optional<LocalityEntity> findByNameIgnoreCase(String name);
    Optional<LocalityEntity> findByNameIgnoreCaseAndActiveTrue(String name);
    java.util.List<LocalityEntity> findByActiveTrue();
}

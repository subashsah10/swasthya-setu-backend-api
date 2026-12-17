package com.swasthyasetu.backend.repository;

import com.swasthyasetu.backend.NeedSnapshotEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;

public interface NeedSnapshotRepository extends JpaRepository<NeedSnapshotEntity, Long> {
    Optional<NeedSnapshotEntity> findByLocalityIgnoreCaseAndSnapshotDateAndDemoData(
            String locality,
            LocalDate snapshotDate,
            boolean demoData
    );
}

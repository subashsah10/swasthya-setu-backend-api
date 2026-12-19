package com.swasthyasetu.backend.repository;

import com.swasthyasetu.backend.NeedSnapshotEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface NeedSnapshotRepository extends JpaRepository<NeedSnapshotEntity, Long> {
    Optional<NeedSnapshotEntity> findByLocalityIgnoreCaseAndSnapshotDateAndDemoData(
            String locality,
            LocalDate snapshotDate,
            boolean demoData
    );

    List<NeedSnapshotEntity> findByLocalityIgnoreCaseAndDemoDataOrderBySnapshotDateDesc(
            String locality,
            boolean demoData
    );

    List<NeedSnapshotEntity>
    findByDemoDataFalseAndSnapshotDateGreaterThanEqualOrderByLocalityAscSnapshotDateAsc(
            LocalDate fromDate
    );

    List<NeedSnapshotEntity>
    findByDemoDataTrueAndSnapshotDateGreaterThanEqualOrderByLocalityAscSnapshotDateAsc(
            LocalDate fromDate
    );

    Optional<NeedSnapshotEntity>
    findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(
            String locality,
            boolean demoData,
            LocalDate snapshotDate
    );

    Optional<NeedSnapshotEntity>
    findFirstByLocalityIgnoreCaseAndDemoDataAndSnapshotDateGreaterThanEqualOrderBySnapshotDateAsc(
            String locality,
            boolean demoData,
            LocalDate snapshotDate
    );
}

package com.swasthyasetu.backend.repository;

import com.swasthyasetu.backend.HealthCampEntity;
import com.swasthyasetu.backend.CampStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface HealthCampRepository extends JpaRepository<HealthCampEntity, Long> {
    List<HealthCampEntity> findTop20ByStatusOrderByCampDateDescIdDesc(CampStatus status);

    List<HealthCampEntity> findTop20ByStatusAndDemoDataFalseOrderByCampDateDescIdDesc(
            CampStatus status
    );
}

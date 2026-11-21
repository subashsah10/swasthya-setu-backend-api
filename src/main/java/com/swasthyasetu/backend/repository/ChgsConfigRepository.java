package com.swasthyasetu.backend.repository;

import com.swasthyasetu.backend.ChgsConfigEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ChgsConfigRepository extends JpaRepository<ChgsConfigEntity, Long> {
}

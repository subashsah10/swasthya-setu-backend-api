package com.swasthyasetu.backend.repository;

import com.swasthyasetu.backend.NgoUserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface NgoUserRepository extends JpaRepository<NgoUserEntity, Long> {
    Optional<NgoUserEntity> findByEmailIgnoreCase(String email);
}

package com.shipit.backend.rollback.repository;

import com.shipit.backend.rollback.entity.RollbackRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RollbackRecordRepository extends JpaRepository<RollbackRecord, UUID> {

    @Query("""
        SELECT r FROM RollbackRecord r
        JOIN FETCH r.targetDeployment td
        JOIN FETCH r.rollbackDeployment rd
        LEFT JOIN FETCH r.triggeredBy u
        WHERE r.project.id = :projectId
        ORDER BY r.createdAt DESC
    """)
    List<RollbackRecord> findAllByProjectIdWithDetails(@Param("projectId") UUID projectId);

    Optional<RollbackRecord> findByRollbackDeploymentId(UUID rollbackDeploymentId);
}

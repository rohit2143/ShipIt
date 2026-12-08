package com.shipit.backend.routing.repository;

import com.shipit.backend.routing.entity.AppRoute;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AppRouteRepository extends JpaRepository<AppRoute, UUID> {

    Optional<AppRoute> findByProjectId(UUID projectId);

    @Query("SELECT r FROM AppRoute r JOIN FETCH r.project p WHERE p.id = :projectId AND p.user.id = :userId")
    Optional<AppRoute> findByProjectIdAndUserId(@Param("projectId") UUID projectId, @Param("userId") UUID userId);

    @Query("SELECT r FROM AppRoute r JOIN FETCH r.project p WHERE p.user.id = :userId ORDER BY r.updatedAt DESC")
    List<AppRoute> findAllByUserIdOrderByUpdatedAtDesc(@Param("userId") UUID userId);

    Optional<AppRoute> findByAppIdentifier(String appIdentifier);

    Optional<AppRoute> findBySubdomainIgnoreCase(String subdomain);

    boolean existsByAppIdentifier(String appIdentifier);

    boolean existsBySubdomainIgnoreCase(String subdomain);
}

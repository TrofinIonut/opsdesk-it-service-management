package com.opsdesk.repository;

import com.opsdesk.domain.Asset;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AssetRepository extends JpaRepository<Asset, Long> {

    Optional<Asset> findByAssetTag(String assetTag);

    @Override
    @EntityGraph(attributePaths = "assignedUser")
    Optional<Asset> findById(Long id);

    @EntityGraph(attributePaths = "assignedUser")
    @Query("""
        SELECT a FROM Asset a
        WHERE (:q IS NULL OR :q = '' OR LOWER(a.name) LIKE LOWER(CONCAT('%', :q, '%'))
                                 OR LOWER(a.assetTag) LIKE LOWER(CONCAT('%', :q, '%'))
                                 OR LOWER(COALESCE(a.manufacturer, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                                 OR LOWER(COALESCE(a.model, '')) LIKE LOWER(CONCAT('%', :q, '%')))
          AND (:type IS NULL OR :type = '' OR a.assetType = :type)
          AND (:status IS NULL OR :status = '' OR a.status = :status)
        ORDER BY a.name
        """)
    Page<Asset> search(@Param("q") String q,
                       @Param("type") String type,
                       @Param("status") String status,
                       Pageable pageable);

    @EntityGraph(attributePaths = "assignedUser")
    List<Asset> findByAssignedUserIdOrderByName(Long userId);
}

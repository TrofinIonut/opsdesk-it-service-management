package com.opsdesk.repository;

import com.opsdesk.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    @Override
    @EntityGraph(attributePaths = "role")
    Optional<User> findById(Long id);

    boolean existsByEmailIgnoreCase(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = "role")
    @Query("SELECT u FROM User u WHERE u.active = true AND u.role.name = 'ADMIN' ORDER BY u.id")
    List<User> lockActiveAdministrators();

    @EntityGraph(attributePaths = "role")
    @Query("""
        SELECT u FROM User u
        WHERE (:q IS NULL OR :q = '' OR LOWER(u.email) LIKE LOWER(CONCAT('%', :q, '%'))
                                OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :q, '%')))
          AND (:roleName IS NULL OR :roleName = '' OR u.role.name = :roleName)
          AND (:active IS NULL OR u.active = :active)
        ORDER BY u.fullName
        """)
    Page<User> search(@Param("q") String q,
                      @Param("roleName") String roleName,
                      @Param("active") Boolean active,
                      Pageable pageable);

    @EntityGraph(attributePaths = "role")
    @Query("SELECT u FROM User u WHERE u.role.name = 'TECHNICIAN' AND u.active = true ORDER BY u.fullName")
    List<User> findActiveTechnicians();
}

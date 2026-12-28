package com.localys.marketplace.repository;

import com.localys.marketplace.model.UserEntity;
import com.localys.marketplace.model.enums.USER_ROLE;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<UserEntity, Long> {

    boolean existsByUsername(String username);
    boolean existsByEmail(String email);

    Optional<UserEntity> findByUsername(String username);
    List<UserEntity> findByEmailIgnoreCase(String email);
    Optional<UserEntity> findByKeycloakId(String keycloakId);
    Optional<UserEntity> findByStripeAccountId(String stripeAccountId);
    List<UserEntity> findByRoleAndEnabledTrue(USER_ROLE role);

    Page<UserEntity> findAllByOrderByCreatedAtDesc(Pageable pageable);

    /** Admin search; the pattern is already lower-case and wrapped in %. */
    @Query("""
            select u from UserEntity u
            where lower(u.username) like :pattern
               or lower(coalesce(u.email, '')) like :pattern
               or lower(coalesce(u.displayName, '')) like :pattern
            order by u.createdAt desc
            """)
    Page<UserEntity> search(@Param("pattern") String pattern, Pageable pageable);
}

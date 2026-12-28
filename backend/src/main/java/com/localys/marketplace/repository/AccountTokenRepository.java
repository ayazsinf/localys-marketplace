package com.localys.marketplace.repository;

import com.localys.marketplace.model.AccountToken;
import com.localys.marketplace.model.enums.AccountTokenPurpose;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;

@Repository
public interface AccountTokenRepository extends JpaRepository<AccountToken, Long> {

    Optional<AccountToken> findByTokenHashAndPurpose(String tokenHash, AccountTokenPurpose purpose);

    /** A new link replaces the older ones of the same kind: only the latest email works. */
    @Modifying
    @Query("delete from AccountToken t where t.user.id = :userId and t.purpose = :purpose and t.usedAt is null")
    int deleteOpen(@Param("userId") Long userId, @Param("purpose") AccountTokenPurpose purpose);

    @Modifying
    @Query("delete from AccountToken t where t.expiresAt < :before")
    int deleteExpiredBefore(@Param("before") OffsetDateTime before);
}

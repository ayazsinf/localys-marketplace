package com.localys.marketplace.repository;

import com.localys.marketplace.model.HomeBanner;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;

public interface HomeBannerRepository extends JpaRepository<HomeBanner, Long> {

    @Query("""
            select b from HomeBanner b
            where b.active = true
              and (b.startsAt is null or b.startsAt <= :now)
              and (b.endsAt is null or b.endsAt > :now)
            order by b.sortOrder, b.id
            """)
    List<HomeBanner> findLive(@Param("now") OffsetDateTime now);

    List<HomeBanner> findAllByOrderBySortOrderAscIdAsc();
}

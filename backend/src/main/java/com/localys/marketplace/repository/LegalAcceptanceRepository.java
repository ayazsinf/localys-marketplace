package com.localys.marketplace.repository;

import com.localys.marketplace.model.LegalAcceptance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface LegalAcceptanceRepository extends JpaRepository<LegalAcceptance, Long> {

    List<LegalAcceptance> findByUsername(String username);
}

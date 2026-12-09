package com.resumefit.market;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MarketReportRepository extends JpaRepository<MarketReport, Long> {

    Optional<MarketReport> findByIdAndUserId(Long id, Long userId);

    List<MarketReport> findAllByUserIdOrderByCreatedAtDesc(Long userId);

    long countByUserId(Long userId);
}

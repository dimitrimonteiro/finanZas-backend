package com.finanzas.finanzas.repository;

import com.finanzas.finanzas.model.PreferenciaDashboard;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PreferenciaDashboardRepository extends JpaRepository<PreferenciaDashboard, Long> {
    Optional<PreferenciaDashboard> findByUserId(String userId);
    long deleteByUserId(String userId);
}

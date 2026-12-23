package com.finanzas.finanzas.repository;

import com.finanzas.finanzas.model.Assinatura;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssinaturaRepository extends JpaRepository<Assinatura, Long> {
    Optional<Assinatura> findByUserId(String userId);
    Optional<Assinatura> findByProvedorAssinaturaId(String provedorAssinaturaId);
    long deleteByUserId(String userId);
}

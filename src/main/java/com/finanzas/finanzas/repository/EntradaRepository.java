package com.finanzas.finanzas.repository;

import com.finanzas.finanzas.model.Entrada;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Repository
public interface EntradaRepository extends JpaRepository<Entrada, Long> {
    List<Entrada> findByUserId(String userId);

    /** Paged variant so callers can ask for just the most recent record. */
    List<Entrada> findByUserId(String userId, Pageable pageable);

    List<Entrada> findByUserIdAndDataBetween(String userId, java.time.LocalDate inicio, java.time.LocalDate fim);

    @Query("SELECT COALESCE(SUM(e.valor), 0) FROM Entrada e WHERE e.userId = :userId")
    BigDecimal sumValorByUserId(String userId);

    boolean existsByRecorrenteIdAndDataBetween(Long recorrenteId, java.time.LocalDate inicio, java.time.LocalDate fim);

    Optional<Entrada> findByIdAndUserId(Long id, String userId);
}
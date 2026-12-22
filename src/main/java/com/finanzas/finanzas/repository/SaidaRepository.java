package com.finanzas.finanzas.repository;

import com.finanzas.finanzas.model.Saida;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Repository
public interface SaidaRepository extends JpaRepository<Saida, Long> {
    List<Saida> findByUserId(String userId);

    /** Paged variant so callers can ask for just the most recent record. */
    List<Saida> findByUserId(String userId, Pageable pageable);

    List<Saida> findByUserIdAndDataBetween(String userId, java.time.LocalDate inicio, java.time.LocalDate fim);

    @Query("SELECT COALESCE(SUM(s.valor), 0) FROM Saida s WHERE s.userId = :userId")
    BigDecimal sumValorByUserId(String userId);

    boolean existsByRecorrenteIdAndDataBetween(Long recorrenteId, java.time.LocalDate inicio, java.time.LocalDate fim);

    List<Saida> findByUserIdAndMetaIdOrderByDataDesc(String userId, Long metaId);

    Optional<Saida> findByIdAndUserId(Long id, String userId);
    List<Saida> findByUserIdAndCartaoIdOrderByDataAsc(String userId, Long cartaoId);
}
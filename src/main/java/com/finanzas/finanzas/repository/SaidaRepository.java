package com.finanzas.finanzas.repository;

import com.finanzas.finanzas.model.Saida;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Modifying;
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


    /** Scope query; see {@code EntradaRepository.findNoEscopo}. */
    @Query("SELECT s FROM Saida s WHERE "
            + "(:incluiPessoal = true AND s.userId = :userId AND s.espacoId IS NULL) "
            + "OR s.espacoId IN :espacoIds")
    List<Saida> findNoEscopo(@Param("userId") String userId,
                             @Param("incluiPessoal") boolean incluiPessoal,
                             @Param("espacoIds") Collection<Long> espacoIds);

    @Query("SELECT COALESCE(SUM(s.valor), 0) FROM Saida s WHERE "
            + "(:incluiPessoal = true AND s.userId = :userId AND s.espacoId IS NULL) "
            + "OR s.espacoId IN :espacoIds")
    BigDecimal sumNoEscopo(@Param("userId") String userId,
                           @Param("incluiPessoal") boolean incluiPessoal,
                           @Param("espacoIds") Collection<Long> espacoIds);

    @Query("SELECT s FROM Saida s WHERE s.data BETWEEN :inicio AND :fim AND ("
            + "(:incluiPessoal = true AND s.userId = :userId AND s.espacoId IS NULL) "
            + "OR s.espacoId IN :espacoIds)")
    List<Saida> findNoEscopoEDataBetween(@Param("userId") String userId,
                                         @Param("incluiPessoal") boolean incluiPessoal,
                                         @Param("espacoIds") Collection<Long> espacoIds,
                                         @Param("inicio") java.time.LocalDate inicio,
                                         @Param("fim") java.time.LocalDate fim);

    /** All contributions of a goal, whoever made them (shared goals). */
    List<Saida> findByMetaIdOrderByDataDesc(Long metaId);

    /** Space deleted/owner left alone: records revert to personal. */
    @Modifying
    @Query("UPDATE Saida s SET s.espacoId = null WHERE s.espacoId = :espacoId")
    int limparEspacoId(@Param("espacoId") Long espacoId);
    long deleteByUserId(String userId);
}

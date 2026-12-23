package com.finanzas.finanzas.repository;

import com.finanzas.finanzas.model.Entrada;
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
public interface EntradaRepository extends JpaRepository<Entrada, Long> {
    List<Entrada> findByUserId(String userId);

    /** Paged variant so callers can ask for just the most recent record. */
    List<Entrada> findByUserId(String userId, Pageable pageable);

    List<Entrada> findByUserIdAndDataBetween(String userId, java.time.LocalDate inicio, java.time.LocalDate fim);

    @Query("SELECT COALESCE(SUM(e.valor), 0) FROM Entrada e WHERE e.userId = :userId")
    BigDecimal sumValorByUserId(String userId);

    boolean existsByRecorrenteIdAndDataBetween(Long recorrenteId, java.time.LocalDate inicio, java.time.LocalDate fim);

    Optional<Entrada> findByIdAndUserId(Long id, String userId);


    /**
     * Scope query (see {@code EscopoVisao}): personal records of the user
     * when {@code incluiPessoal}, plus records of the given spaces. Callers
     * pass {@code List.of(-1L)} instead of an empty collection.
     */
    @Query("SELECT e FROM Entrada e WHERE "
            + "(:incluiPessoal = true AND e.userId = :userId AND e.espacoId IS NULL) "
            + "OR e.espacoId IN :espacoIds")
    List<Entrada> findNoEscopo(@Param("userId") String userId,
                               @Param("incluiPessoal") boolean incluiPessoal,
                               @Param("espacoIds") Collection<Long> espacoIds);

    @Query("SELECT COALESCE(SUM(e.valor), 0) FROM Entrada e WHERE "
            + "(:incluiPessoal = true AND e.userId = :userId AND e.espacoId IS NULL) "
            + "OR e.espacoId IN :espacoIds")
    BigDecimal sumNoEscopo(@Param("userId") String userId,
                           @Param("incluiPessoal") boolean incluiPessoal,
                           @Param("espacoIds") Collection<Long> espacoIds);

    @Query("SELECT e FROM Entrada e WHERE e.data BETWEEN :inicio AND :fim AND ("
            + "(:incluiPessoal = true AND e.userId = :userId AND e.espacoId IS NULL) "
            + "OR e.espacoId IN :espacoIds)")
    List<Entrada> findNoEscopoEDataBetween(@Param("userId") String userId,
                                           @Param("incluiPessoal") boolean incluiPessoal,
                                           @Param("espacoIds") Collection<Long> espacoIds,
                                           @Param("inicio") java.time.LocalDate inicio,
                                           @Param("fim") java.time.LocalDate fim);

    /** Space deleted/owner left alone: records revert to personal. */
    @Modifying
    @Query("UPDATE Entrada e SET e.espacoId = null WHERE e.espacoId = :espacoId")
    int limparEspacoId(@Param("espacoId") Long espacoId);
    long deleteByUserId(String userId);
}

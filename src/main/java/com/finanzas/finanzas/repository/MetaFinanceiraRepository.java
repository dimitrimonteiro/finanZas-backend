package com.finanzas.finanzas.repository;

import com.finanzas.finanzas.model.MetaFinanceira;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MetaFinanceiraRepository extends JpaRepository<MetaFinanceira, Long> {
    List<MetaFinanceira> findByUserId(String userId);

    Optional<MetaFinanceira> findByIdAndUserId(Long id, String userId);


    /** Scope query; see {@code EntradaRepository.findNoEscopo}. */
    @Query("SELECT m FROM MetaFinanceira m WHERE "
            + "(:incluiPessoal = true AND m.userId = :userId AND m.espacoId IS NULL) "
            + "OR m.espacoId IN :espacoIds")
    List<MetaFinanceira> findNoEscopo(@Param("userId") String userId,
                                      @Param("incluiPessoal") boolean incluiPessoal,
                                      @Param("espacoIds") Collection<Long> espacoIds);

    /** Space deleted/owner left alone: records revert to personal. */
    @Modifying
    @Query("UPDATE MetaFinanceira m SET m.espacoId = null WHERE m.espacoId = :espacoId")
    int limparEspacoId(@Param("espacoId") Long espacoId);
    long deleteByUserId(String userId);
}

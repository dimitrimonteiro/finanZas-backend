package com.finanzas.finanzas.repository;

import com.finanzas.finanzas.model.Assinatura;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssinaturaRepository extends JpaRepository<Assinatura, Long> {
    Optional<Assinatura> findByUserId(String userId);
    Optional<Assinatura> findByProvedorAssinaturaId(String provedorAssinaturaId);
    long deleteByUserId(String userId);

    /**
     * Evidência de que a conta já usava o FinanZas antes do lançamento:
     * qualquer registro próprio criado antes do corte (ou legado sem data).
     * Cobre quem tinha acesso mas só volta depois de 01/01/2027.
     */
    @Query("""
            select case when
              (select count(e) from Entrada e where e.userId = :userId
                 and (e.criadoEm is null or e.criadoEm < :corte))
            + (select count(s) from Saida s where s.userId = :userId
                 and (s.criadoEm is null or s.criadoEm < :corte))
            + (select count(m) from MetaFinanceira m where m.userId = :userId
                 and (m.criadoEm is null or m.criadoEm < :corte))
            + (select count(r) from RecorrenteTransacao r where r.userId = :userId
                 and (r.criadoEm is null or r.criadoEm < :corte))
            + (select count(v) from VinculoWhatsapp v where v.userId = :userId
                 and (v.criadoEm is null or v.criadoEm < :corte))
            + (select count(es) from EspacoCompartilhado es where es.donoUserId = :userId
                 and (es.criadoEm is null or es.criadoEm < :corte))
            + (select count(me) from MembroEspaco me where me.userId = :userId
                 and (me.entrouEm is null or me.entrouEm < :corte))
            + (select count(c) from ConviteEspaco c
                 where (c.criadoPorUserId = :userId or c.aceitoPorUserId = :userId)
                 and (c.criadoEm is null or c.criadoEm < :corte))
            + (select count(a) from Assinatura a where a.userId = :userId
                 and a.criadoEm is not null and a.criadoEm < :corteInstant)
            > 0 then true else false end
            """)
    boolean temRegistroAnteriorAoLancamento(
            @Param("userId") String userId,
            @Param("corte") LocalDateTime corte,
            @Param("corteInstant") Instant corteInstant);
}

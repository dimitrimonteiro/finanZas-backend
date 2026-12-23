package com.finanzas.finanzas.repository;

import com.finanzas.finanzas.model.ConviteEspaco;
import com.finanzas.finanzas.model.StatusConvite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ConviteEspacoRepository extends JpaRepository<ConviteEspaco, Long> {
    Optional<ConviteEspaco> findByCodigoHash(String codigoHash);
    List<ConviteEspaco> findByEspacoIdOrderByCriadoEmDesc(Long espacoId);
    List<ConviteEspaco> findByEmailConvidadoIgnoreCaseAndStatusOrderByCriadoEmDesc(
            String emailConvidado, StatusConvite status);
    Optional<ConviteEspaco> findByIdAndEspacoId(Long id, Long espacoId);
    void deleteByEspacoId(Long espacoId);
    long deleteByCriadoPorUserId(String criadoPorUserId);
    long deleteByEmailConvidadoIgnoreCase(String emailConvidado);
    long deleteByAceitoPorUserId(String aceitoPorUserId);
}

package com.finanzas.finanzas.repository;

import com.finanzas.finanzas.model.MembroEspaco;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface MembroEspacoRepository extends JpaRepository<MembroEspaco, Long> {
    List<MembroEspaco> findByUserIdOrderByEntrouEmAsc(String userId);
    List<MembroEspaco> findByEspacoIdOrderByEntrouEmAsc(Long espacoId);
    List<MembroEspaco> findByEspacoIdIn(Collection<Long> espacoIds);
    Optional<MembroEspaco> findByEspacoIdAndUserId(Long espacoId, String userId);
    boolean existsByEspacoIdAndUserId(Long espacoId, String userId);
    long countByEspacoId(Long espacoId);
    void deleteByEspacoIdAndUserId(Long espacoId, String userId);
    void deleteByEspacoId(Long espacoId);
    long deleteByUserId(String userId);
}

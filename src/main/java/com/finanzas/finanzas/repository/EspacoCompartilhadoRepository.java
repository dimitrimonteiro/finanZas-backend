package com.finanzas.finanzas.repository;

import com.finanzas.finanzas.model.EspacoCompartilhado;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface EspacoCompartilhadoRepository extends JpaRepository<EspacoCompartilhado, Long> {
}

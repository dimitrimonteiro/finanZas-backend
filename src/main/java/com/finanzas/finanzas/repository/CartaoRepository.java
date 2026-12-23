package com.finanzas.finanzas.repository;
import com.finanzas.finanzas.model.Cartao;import org.springframework.data.jpa.repository.JpaRepository;import java.util.*;
public interface CartaoRepository extends JpaRepository<Cartao,Long>{List<Cartao> findByUserId(String u);Optional<Cartao> findByIdAndUserId(Long id,String u);    long deleteByUserId(String u);
}

package com.finanzas.finanzas.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = "userId"))
public class PreferenciaDashboard {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private String userId;
    @Column(nullable = false, length = 8000)
    private String layoutJson = "";
    // Conta casal ligada/desligada pelo usuário (solteiro esconde a UI
    // compartilhada). Null em linhas antigas = ligado, o padrão histórico.
    private Boolean casalAtivo;
    public PreferenciaDashboard() {}
    public Long getId() { return id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getLayoutJson() { return layoutJson; }
    public void setLayoutJson(String layoutJson) { this.layoutJson = layoutJson; }
    public boolean isCasalAtivo() { return casalAtivo == null || casalAtivo; }
    public void setCasalAtivo(Boolean casalAtivo) { this.casalAtivo = casalAtivo; }
}

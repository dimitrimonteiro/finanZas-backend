package com.finanzas.finanzas.dto;

import jakarta.validation.constraints.NotNull;

public record CasalPreferenciaRequest(
        @NotNull(message = "é obrigatório") Boolean ativo) {}

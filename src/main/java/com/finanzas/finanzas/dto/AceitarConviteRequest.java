package com.finanzas.finanzas.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AceitarConviteRequest(
        @NotBlank(message = "é obrigatório")
        @Size(max = 32, message = "deve ter no máximo 32 caracteres")
        String codigo) {}

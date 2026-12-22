package com.finanzas.finanzas.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DashboardLayoutRequest(
        @NotBlank(message = "é obrigatório")
        @Size(max = 8000, message = "layout muito grande") String layoutJson) {}

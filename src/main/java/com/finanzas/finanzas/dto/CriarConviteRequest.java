package com.finanzas.finanzas.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/**
 * @param email optional; when set, only that account can accept the invite
 *              (matched against the JWT e-mail, case-insensitive). When
 *              null/blank, anyone holding the code can accept.
 */
public record CriarConviteRequest(
        @Email(message = "deve ser um e-mail válido")
        @Size(max = 254, message = "deve ter no máximo 254 caracteres")
        String email) {}

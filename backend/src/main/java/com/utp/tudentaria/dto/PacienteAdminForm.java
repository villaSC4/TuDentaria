package com.utp.tudentaria.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PacienteAdminForm(
        @NotBlank @Size(max = 100) String nombre,
        @NotBlank @Size(max = 100) String apellido,
        @Pattern(regexp = "^$|\\d{8}", message = "El DNI debe tener exactamente 8 dígitos.") String dni,
        @Size(max = 20) String telefono,
        @Email @Size(max = 100) String email) {
}

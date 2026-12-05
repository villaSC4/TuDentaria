package com.utp.tudentaria.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PublicacionBlogForm(
        @NotBlank @Size(max = 255) String titulo,
        @NotBlank String contenido,
        @Size(max = 255) String imagenUrl,
        @Positive Integer autorId) {
}

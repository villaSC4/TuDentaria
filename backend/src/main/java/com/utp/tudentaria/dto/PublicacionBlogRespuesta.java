package com.utp.tudentaria.dto;

import com.utp.tudentaria.model.PublicacionBlog;

import java.time.LocalDateTime;

public record PublicacionBlogRespuesta(Integer id, String titulo, String contenido, String imagenUrl,
                                       LocalDateTime fechaPublicacion, Integer autorId, String autorNombre) {
    public static PublicacionBlogRespuesta de(PublicacionBlog publicacion) {
        var autor = publicacion.getAutor();
        return new PublicacionBlogRespuesta(publicacion.getId(), publicacion.getTitulo(),
                publicacion.getContenido(), publicacion.getImagenUrl(), publicacion.getFechaPublicacion(),
                autor == null ? null : autor.getId(), autor == null ? null : autor.getNombre());
    }
}

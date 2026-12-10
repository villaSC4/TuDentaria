package com.utp.tudentaria.service;

import com.utp.tudentaria.dto.PublicacionBlogForm;
import com.utp.tudentaria.model.Doctor;
import com.utp.tudentaria.model.PublicacionBlog;
import com.utp.tudentaria.repository.DoctorRepository;
import com.utp.tudentaria.repository.PublicacionBlogRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class PublicacionBlogService {
    private final PublicacionBlogRepository publicaciones;
    private final DoctorRepository doctores;

    public PublicacionBlogService(PublicacionBlogRepository publicaciones, DoctorRepository doctores) {
        this.publicaciones = publicaciones;
        this.doctores = doctores;
    }

    @Transactional(readOnly = true)
    public List<PublicacionBlog> listar() {
        return publicaciones.findAllByOrderByFechaPublicacionDesc();
    }

    @Transactional(readOnly = true)
    public Optional<PublicacionBlog> buscarPorId(Integer id) {
        return publicaciones.findById(id);
    }

    public PublicacionBlog crear(PublicacionBlogForm form) {
        PublicacionBlog publicacion = new PublicacionBlog();
        aplicar(publicacion, form);
        return publicaciones.save(publicacion);
    }

    public PublicacionBlog actualizar(Integer id, PublicacionBlogForm form) {
        PublicacionBlog publicacion = publicaciones.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Publicación no encontrada."));
        aplicar(publicacion, form);
        return publicaciones.save(publicacion);
    }

    public void eliminar(Integer id) {
        PublicacionBlog publicacion = publicaciones.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Publicación no encontrada."));
        publicaciones.delete(publicacion);
    }

    private void aplicar(PublicacionBlog publicacion, PublicacionBlogForm form) {
        publicacion.setTitulo(form.titulo().trim());
        publicacion.setContenido(form.contenido().trim());
        publicacion.setImagenUrl(form.imagenUrl() == null || form.imagenUrl().isBlank()
                ? null : form.imagenUrl().trim());
        Doctor autor = form.autorId() == null ? null : doctores.findById(form.autorId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Doctor autor no encontrado."));
        publicacion.setAutor(autor);
    }
}

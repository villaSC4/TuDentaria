package com.utp.tudentaria.controller;

import com.utp.tudentaria.dto.PublicacionBlogForm;
import com.utp.tudentaria.dto.PublicacionBlogRespuesta;
import com.utp.tudentaria.service.PublicacionBlogService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/blog/publicaciones")
public class PublicacionBlogRestController {
    private final PublicacionBlogService publicaciones;

    public PublicacionBlogRestController(PublicacionBlogService publicaciones) {
        this.publicaciones = publicaciones;
    }

    @GetMapping
    public List<PublicacionBlogRespuesta> listar() {
        return publicaciones.listar().stream().map(PublicacionBlogRespuesta::de).toList();
    }

    @GetMapping("/{id}")
    public PublicacionBlogRespuesta buscarPorId(@PathVariable Integer id) {
        return publicaciones.buscarPorId(id).map(PublicacionBlogRespuesta::de)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Publicación no encontrada."));
    }

    @PostMapping
    public ResponseEntity<PublicacionBlogRespuesta> crear(@Valid @RequestBody PublicacionBlogForm form) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(PublicacionBlogRespuesta.de(publicaciones.crear(form)));
    }

    @PutMapping("/{id}")
    public PublicacionBlogRespuesta actualizar(@PathVariable Integer id,
                                               @Valid @RequestBody PublicacionBlogForm form) {
        return PublicacionBlogRespuesta.de(publicaciones.actualizar(id, form));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Integer id) {
        publicaciones.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}

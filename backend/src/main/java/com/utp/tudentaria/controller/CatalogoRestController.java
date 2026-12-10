package com.utp.tudentaria.controller;
import com.utp.tudentaria.dto.EspecialidadForm;
import com.utp.tudentaria.dto.EspecialidadRespuesta;
import com.utp.tudentaria.service.EspecialidadService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import org.springframework.web.server.ResponseStatusException;
@RestController
public class CatalogoRestController {
    private final EspecialidadService especialidades;
    public CatalogoRestController(EspecialidadService especialidades) { this.especialidades = especialidades; }
    @GetMapping("/api/especialidades")
    public List<EspecialidadRespuesta> listar() {
        return especialidades.listarTodas().stream().map(EspecialidadRespuesta::de).toList();
    }

    @GetMapping("/api/especialidades/{id}")
    public EspecialidadRespuesta buscarPorId(@PathVariable Integer id) {
        return especialidades.buscarPorId(id).map(EspecialidadRespuesta::de)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Especialidad no encontrada."));
    }

    @PostMapping("/api/especialidades")
    public ResponseEntity<EspecialidadRespuesta> crear(@Valid @RequestBody EspecialidadForm form) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(EspecialidadRespuesta.de(especialidades.crear(form)));
    }

    @PutMapping("/api/especialidades/{id}")
    public EspecialidadRespuesta actualizar(@PathVariable Integer id, @Valid @RequestBody EspecialidadForm form) {
        return EspecialidadRespuesta.de(especialidades.actualizar(id, form));
    }

    @DeleteMapping("/api/especialidades/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Integer id) {
        especialidades.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}

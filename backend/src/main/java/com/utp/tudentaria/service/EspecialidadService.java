package com.utp.tudentaria.service;

import com.utp.tudentaria.model.Especialidad;
import com.utp.tudentaria.dto.EspecialidadForm;
import com.utp.tudentaria.repository.DoctorRepository;
import com.utp.tudentaria.repository.EspecialidadRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class EspecialidadService {
 
    private final EspecialidadRepository especialidadRepository;
    private final DoctorRepository doctorRepository;

    public EspecialidadService(EspecialidadRepository especialidadRepository, DoctorRepository doctorRepository) {
        this.especialidadRepository = especialidadRepository;
        this.doctorRepository = doctorRepository;
    }

    public List<Especialidad> listarTodas() {
        return especialidadRepository.findAll();
    }

    public Optional<Especialidad> buscarPorId(Integer id) {
        return especialidadRepository.findById(id);
    }

    @Transactional
    public Especialidad crear(EspecialidadForm form) {
        validarNombreDisponible(form.nombre(), null);
        return especialidadRepository.save(new Especialidad(form.nombre().trim(), normalizar(form.descripcion())));
    }

    @Transactional
    public Especialidad actualizar(Integer id, EspecialidadForm form) {
        Especialidad especialidad = especialidadRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Especialidad no encontrada."));
        validarNombreDisponible(form.nombre(), id);
        especialidad.setNombre(form.nombre().trim());
        especialidad.setDescripcion(normalizar(form.descripcion()));
        return especialidadRepository.save(especialidad);
    }

    @Transactional
    public void eliminar(Integer id) {
        Especialidad especialidad = especialidadRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Especialidad no encontrada."));
        if (doctorRepository.existsByEspecialidadObj_Id(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede eliminar la especialidad porque tiene doctores asociados.");
        }
        especialidadRepository.delete(especialidad);
    }

    private void validarNombreDisponible(String nombre, Integer idActual) {
        especialidadRepository.findByNombreIgnoreCase(nombre.trim())
                .filter(especialidad -> !especialidad.getId().equals(idActual))
                .ifPresent(especialidad -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "El nombre de la especialidad ya existe.");
                });
    }

    private String normalizar(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
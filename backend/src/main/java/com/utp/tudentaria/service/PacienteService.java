package com.utp.tudentaria.service;



import com.utp.tudentaria.model.Paciente;
import com.utp.tudentaria.dto.PacienteAdminForm;
import com.utp.tudentaria.repository.CitaRepository;
import com.utp.tudentaria.repository.PacienteRepository;
import com.utp.tudentaria.repository.UsuarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class PacienteService {
  private final PacienteRepository pacienteRepository;
  private final CitaRepository citaRepository;
  private final UsuarioRepository usuarioRepository;

    public PacienteService(PacienteRepository pacienteRepository, CitaRepository citaRepository,
                           UsuarioRepository usuarioRepository) {
        this.pacienteRepository = pacienteRepository;
        this.citaRepository = citaRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @Transactional(readOnly = true)
    public List<Paciente> listar() {
        return pacienteRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<Paciente> buscarPorId(Integer id) {
        return pacienteRepository.findById(id);
    }

    public Paciente crear(PacienteAdminForm form) {
        validarDniDisponible(form.dni(), null);
        return pacienteRepository.save(new Paciente(limpiar(form.nombre()), limpiar(form.apellido()),
                normalizarOpcional(form.dni()), normalizarOpcional(form.telefono()),
                normalizarOpcional(form.email())));
    }

    public Paciente actualizar(Integer id, PacienteAdminForm form) {
        Paciente paciente = pacienteRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Paciente no encontrado."));
        validarDniDisponible(form.dni(), id);
        paciente.setNombre(limpiar(form.nombre()));
        paciente.setApellido(limpiar(form.apellido()));
        paciente.setDni(normalizarOpcional(form.dni()));
        paciente.setTelefono(normalizarOpcional(form.telefono()));
        paciente.setEmail(normalizarOpcional(form.email()));
        return pacienteRepository.save(paciente);
    }

    public void eliminar(Integer id) {
        Paciente paciente = pacienteRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Paciente no encontrado."));
        if (citaRepository.existsByPaciente_Id(id) || usuarioRepository.existsByPacienteId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede eliminar el paciente porque tiene citas o una cuenta vinculada.");
        }
        pacienteRepository.delete(paciente);
    }

    private void validarDniDisponible(String dni, Integer idActual) {
        String normalizado = normalizarOpcional(dni);
        if (normalizado == null) return;
        pacienteRepository.findByDni(normalizado)
                .filter(paciente -> !paciente.getId().equals(idActual))
                .ifPresent(paciente -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "El DNI ya está registrado.");
                });
    }

    private String limpiar(String valor) {
        return valor.trim();
    }

    private String normalizarOpcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    /**
     * El DNI identifica al paciente: si ya existe se reutiliza SIN modificar sus datos
     * (así nadie altera los datos de otra persona escribiendo su DNI); si no, se crea.
     */
    public Paciente obtenerOCrear(String dni, String nombre, String apellido, String telefono, String email) {
        return pacienteRepository.findByDni(dni)
                .orElseGet(() -> pacienteRepository.save(new Paciente(nombre, apellido, dni, telefono, email)));
    }
}
package com.utp.tudentaria.dto;

import com.utp.tudentaria.model.Paciente;

public record PacienteRespuesta(Integer id, String nombre, String apellido, String dni,
                                String telefono, String email) {
    public static PacienteRespuesta de(Paciente paciente) {
        return new PacienteRespuesta(paciente.getId(), paciente.getNombre(), paciente.getApellido(),
                paciente.getDni(), paciente.getTelefono(), paciente.getEmail());
    }
}

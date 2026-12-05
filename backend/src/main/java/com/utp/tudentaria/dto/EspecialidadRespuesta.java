package com.utp.tudentaria.dto;

import com.utp.tudentaria.model.Especialidad;

public record EspecialidadRespuesta(Integer id, String nombre, String descripcion) {
    public static EspecialidadRespuesta de(Especialidad especialidad) {
        return new EspecialidadRespuesta(especialidad.getId(), especialidad.getNombre(),
                especialidad.getDescripcion());
    }
}

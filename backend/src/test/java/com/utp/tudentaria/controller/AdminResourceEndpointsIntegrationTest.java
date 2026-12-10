package com.utp.tudentaria.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.utp.tudentaria.model.Cita;
import com.utp.tudentaria.model.Doctor;
import com.utp.tudentaria.model.Especialidad;
import com.utp.tudentaria.model.EstadoCita;
import com.utp.tudentaria.model.Paciente;
import com.utp.tudentaria.repository.CitaRepository;
import com.utp.tudentaria.repository.DoctorRepository;
import com.utp.tudentaria.repository.EspecialidadRepository;
import com.utp.tudentaria.repository.PacienteRepository;
import com.utp.tudentaria.repository.PublicacionBlogRepository;
import com.utp.tudentaria.repository.RolRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "app.admin.email=admin.resources@example.com",
        "app.admin.password=ResourcesTest123!",
        "app.seed-demo=false",
        "app.google.client-id="
})
@AutoConfigureMockMvc
@Transactional
class AdminResourceEndpointsIntegrationTest {
    private static final String ADMIN_EMAIL = "admin.resources@example.com";
    private static final String ADMIN_PASSWORD = "ResourcesTest123!";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired PacienteRepository pacientes;
    @Autowired CitaRepository citas;
    @Autowired EspecialidadRepository especialidades;
    @Autowired DoctorRepository doctores;
    @Autowired PublicacionBlogRepository publicaciones;
    @Autowired RolRepository roles;

    @Test
    void gestionaPacientesValidaAccesoDuplicadosYRelaciones() throws Exception {
        String adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        mvc.perform(get("/api/admin/pacientes")).andExpect(status().isUnauthorized());
        String userToken = registrarUsuario().path("email").asText();
        userToken = login(userToken, "Prueba123!");
        mvc.perform(get("/api/admin/pacientes").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        String dni = dniNuevo();
        String body = json.writeValueAsString(Map.of("nombre", "Paciente API", "apellido", "Prueba",
                "dni", dni, "telefono", "900123456", "email", "paciente." + dni + "@example.com"));
        String created = mvc.perform(post("/api/admin/pacientes").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dni").value(dni))
                .andExpect(jsonPath("$.citas").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        int id = json.readTree(created).path("id").asInt();

        mvc.perform(get("/api/admin/pacientes/{id}", id).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        mvc.perform(post("/api/admin/pacientes").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/admin/pacientes/{id}", id).header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("nombre", "Paciente Editado", "apellido", "Prueba",
                                "dni", dni, "telefono", "900123456", "email", "editado@example.com"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Paciente Editado"));
        mvc.perform(delete("/api/admin/pacientes/{id}", id).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/admin/pacientes/{id}", id).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        Paciente relacionado = pacientes.save(new Paciente("Paciente", "Relacionado", dniNuevo(), null, null));
        Cita cita = new Cita();
        cita.setPaciente(relacionado);
        cita.setNombre(relacionado.getNombre());
        cita.setApellido(relacionado.getApellido());
        cita.setFecha(LocalDate.now().plusDays(1));
        cita.setHora(LocalTime.of(10, 0));
        cita.setEstado(EstadoCita.PENDIENTE);
        citas.save(cita);
        mvc.perform(delete("/api/admin/pacientes/{id}", relacionado.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/admin/pacientes").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"\",\"apellido\":\"Prueba\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void gestionaEspecialidadesConLecturaPublicaYConflictoPorDoctorAsociado() throws Exception {
        String adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        mvc.perform(get("/api/especialidades")).andExpect(status().isOk());
        mvc.perform(post("/api/especialidades").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Especialidad sin permiso\"}"))
                .andExpect(status().isUnauthorized());
        JsonNode user = registrarUsuario();
        String userToken = login(user.path("email").asText(), "Prueba123!");
        mvc.perform(post("/api/especialidades").header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Especialidad de usuario\"}"))
                .andExpect(status().isForbidden());

        String nombre = "Especialidad " + UUID.randomUUID();
        String request = json.writeValueAsString(Map.of("nombre", nombre, "descripcion", "Descripción"));
        String response = mvc.perform(post("/api/especialidades").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        int id = json.readTree(response).path("id").asInt();

        mvc.perform(get("/api/especialidades/{id}", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value(nombre));
        mvc.perform(post("/api/especialidades").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("nombre", nombre.toUpperCase()))))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/especialidades/{id}", id).header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("nombre", nombre + " actualizada"))))
                .andExpect(status().isOk());

        Especialidad especialidad = especialidades.findById(id).orElseThrow();
        Doctor doctor = new Doctor("Doctor de prueba", especialidad.getNombre(), null);
        doctor.setEspecialidadObj(especialidad);
        doctores.save(doctor);
        mvc.perform(delete("/api/especialidades/{id}", id).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/especialidades/999999")).andExpect(status().isNotFound());
    }

    @Test
    void blogEsPublicoParaLecturaYRestringidoParaEscritura() throws Exception {
        mvc.perform(get("/api/blog/publicaciones")).andExpect(status().isOk());
        mvc.perform(post("/api/blog/publicaciones").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Sin permiso\",\"contenido\":\"Texto\"}"))
                .andExpect(status().isUnauthorized());

        String adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        JsonNode user = registrarUsuario();
        String userToken = login(user.path("email").asText(), "Prueba123!");
        mvc.perform(post("/api/blog/publicaciones").header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Sin permiso\",\"contenido\":\"Texto\"}"))
                .andExpect(status().isForbidden());
        String request = json.writeValueAsString(Map.of("titulo", "Publicación API " + UUID.randomUUID(),
                "contenido", "Contenido de ejemplo"));
        String response = mvc.perform(post("/api/blog/publicaciones")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        int id = json.readTree(response).path("id").asInt();

        mvc.perform(get("/api/blog/publicaciones/{id}", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido").value("Contenido de ejemplo"));
        mvc.perform(put("/api/blog/publicaciones/{id}", id).header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("titulo", "Publicación editada",
                                "contenido", "Contenido actualizado"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.titulo").value("Publicación editada"));
        mvc.perform(delete("/api/blog/publicaciones/{id}", id).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/blog/publicaciones/{id}", id)).andExpect(status().isNotFound());
        assertFalse(publicaciones.existsById(id));
    }

    @Test
    void detallesDeUsuarioYCitaNoExponenLaContraseñaYRespetanPermisos() throws Exception {
        String adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        JsonNode registro = registrarUsuario();
        int userId = registro.path("id").asInt();
        String userToken = login(registro.path("email").asText(), "Prueba123!");

        mvc.perform(get("/api/admin/usuarios/{id}", userId).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(registro.path("email").asText()))
                .andExpect(jsonPath("$.password").doesNotExist());
        String usuariosJson = mvc.perform(get("/api/admin/usuarios")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(usuariosJson.contains("\"password\""));
        mvc.perform(get("/api/admin/usuarios/999999").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/usuarios/{id}", userId).header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/usuarios").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("nombre", "Usuario duplicado",
                                "apellido", "Prueba", "email", registro.path("email").asText(),
                                "password", "Prueba123!",
                                "idRol", roles.findByNombre("ROLE_USER").orElseThrow().getId()))))
                .andExpect(status().isConflict());

        Paciente paciente = pacientes.save(new Paciente("Cita", "Detalle", dniNuevo(), null, null));
        Cita cita = new Cita();
        cita.setPaciente(paciente);
        cita.setNombre(paciente.getNombre());
        cita.setApellido(paciente.getApellido());
        cita.setFecha(LocalDate.now().plusDays(2));
        cita.setHora(LocalTime.of(11, 0));
        cita.setEstado(EstadoCita.ACEPTADA);
        int citaId = citas.save(cita).getId();
        mvc.perform(get("/api/admin/citas/{id}", citaId).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ACEPTADA"));
        mvc.perform(get("/api/admin/citas/999999").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/citas/{id}", citaId).header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());
    }

    private String login(String email, String password) throws Exception {
        String response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response).path("accessToken").asText();
    }

    private JsonNode registrarUsuario() throws Exception {
        String dni = dniNuevo();
        String email = "recurso." + dni + "@example.com";
        String response = mvc.perform(post("/api/auth/registro").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "nombre", "Usuario", "apellido", "Prueba", "dni", dni,
                                "telefono", "900123456", "email", email,
                                "password", "Prueba123!", "confirmarPassword", "Prueba123!"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        ObjectNode node = json.readTree(response).deepCopy();
        node.put("email", email);
        return node;
    }

    private String dniNuevo() {
        return String.valueOf(10_000_000 + Math.floorMod(UUID.randomUUID().hashCode(), 89_999_999));
    }
}

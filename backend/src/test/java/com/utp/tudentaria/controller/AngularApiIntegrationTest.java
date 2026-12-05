package com.utp.tudentaria.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.utp.tudentaria.model.Usuario;
import com.utp.tudentaria.repository.UsuarioRepository;
import com.utp.tudentaria.repository.RolRepository;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={"app.admin.email=admin.integration@example.com","app.admin.password=AdminTest123!","app.google.client-id=","spring.datasource.url=jdbc:h2:mem:angular_api;DB_CLOSE_DELAY=-1"})
@AutoConfigureMockMvc
class AngularApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JwtDecoder decoder;
    @Autowired JwtEncoder encoder;
    @Autowired UsuarioRepository usuarios;
    @Autowired RolRepository roles;
    @Autowired PasswordEncoder passwordEncoder;

    private String register(String suffix) throws Exception {
        String digits = String.format("%08d", Math.abs(suffix.hashCode()) % 100000000);
        String email="test"+suffix+"@example.com";
        mvc.perform(post("/api/auth/registro").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of(
            "nombre","Prueba","apellido","Angular","dni",digits,"telefono","987654321","email",email,
            "password","Prueba123!","confirmarPassword","Prueba123!"))))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.password").doesNotExist()).andExpect(jsonPath("$.roles[0]").value("ROLE_USER"));
        return email;
    }
    private String login(String email,String password) throws Exception {
        var response=mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email",email,"password",password))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.usuario.password").doesNotExist()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("accessToken").asText();
    }
    private int crearCita(String email, String dni, LocalDate fecha, String hora) throws Exception {
        String body = json.writeValueAsString(Map.of(
            "nombre", "Paciente", "apellido", "Prueba", "dni", dni, "telefono", "987654321",
            "email", email, "fecha", fecha.toString(), "hora", hora, "motivo", "Consulta"));
        String response = mvc.perform(post("/api/citas").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).path("id").asInt();
    }
    @Test void loginEmiteJwtFirmadoYPermitePerfil() throws Exception {
        String email=register("jwt");String token=login(email,"Prueba123!");
        assertEquals(email,decoder.decode(token).getSubject());
        mvc.perform(get("/api/perfil").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email)).andExpect(jsonPath("$.password").doesNotExist());
    }
    @Test void rechazaCredencialesYJwtAlterado() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"nadie@example.com\",\"password\":\"incorrecta\"}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/perfil").header("Authorization","Bearer abc.def.ghi")).andExpect(status().isUnauthorized());
    }
    @Test void googleSignInInformaCuandoFaltaLaConfiguracion() throws Exception {
        mvc.perform(get("/api/auth/google/config"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.clientId").value(""));
        mvc.perform(post("/api/auth/google").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("credential","token"))))
            .andExpect(status().isServiceUnavailable());
    }
    @Test void protegeLecturasPrivadasYEscritura() throws Exception {
        mvc.perform(get("/api/admin/usuarios")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/citas/mias")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/doctores").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/doctores")).andExpect(status().isOk());
        String token=login(register("permisos"),"Prueba123!");
        mvc.perform(get("/api/admin/resumen").header("Authorization","Bearer "+token)).andExpect(status().isForbidden());
        mvc.perform(post("/api/tratamientos").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
    }
    @Test void adminAccedeSinExponerHashes() throws Exception {
        String token=login("admin.integration@example.com","AdminTest123!");
        mvc.perform(get("/api/admin/resumen").header("Authorization","Bearer "+token)).andExpect(status().isOk());
        mvc.perform(get("/api/admin/usuarios").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andExpect(jsonPath("$[*].password").isEmpty());
    }
    @Test void listaAdminDevuelveCitasCompletasConSusEstados() throws Exception {
        String token = login("admin.integration@example.com", "AdminTest123!");
        LocalDate fecha = LocalDate.now().plusDays(5);
        while (fecha.getDayOfWeek() == DayOfWeek.SUNDAY) fecha = fecha.plusDays(1);
        String[] emails = {
            "cita.lista.primera@example.com",
            "cita.lista.segunda@example.com",
            "cita.lista.tercera@example.com"
        };
        int[] ids = {
            crearCita(emails[0], "30303030", fecha, "10:00"),
            crearCita(emails[1], "40404040", fecha, "11:00"),
            crearCita(emails[2], "50505050", fecha, "12:00")
        };
        mvc.perform(patch("/api/admin/citas/" + ids[0]).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"ACEPTADA\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ACEPTADA"));
        mvc.perform(patch("/api/admin/citas/" + ids[1]).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"CANCELADA\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CANCELADA"));

        var response = mvc.perform(get("/api/admin/citas").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var citas = json.readTree(response);
        assertTrue(citas.isArray());
        for (int i = 0; i < emails.length; i++) {
            com.fasterxml.jackson.databind.JsonNode cita = null;
            for (var item : citas) {
                if (emails[i].equals(item.path("email").asText())) {
                    cita = item;
                    break;
                }
            }
            assertNotNull(cita, "No se encontró la cita de " + emails[i]);
            assertEquals("Paciente", cita.path("nombre").asText());
            assertEquals("Prueba", cita.path("apellido").asText());
            assertEquals("987654321", cita.path("telefono").asText());
            assertEquals(i == 0 ? "ACEPTADA" : i == 1 ? "CANCELADA" : "PENDIENTE",
                cita.path("estado").asText());
            assertTrue(cita.path("doctor").isTextual());
            assertTrue(cita.path("tratamiento").isTextual());
            assertFalse(cita.has("paciente"));
        }
        mvc.perform(get("/api/admin/resumen").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.citas").isNumber());
    }
    @Test void validaCamposYContrasenas() throws Exception {
        mvc.perform(post("/api/auth/registro").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores.email").exists());
        mvc.perform(post("/api/auth/registro").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of(
          "nombre","Prueba","apellido","Angular","dni","90909090","telefono","987654321","email","mismatch@example.com","password","Prueba123!","confirmarPassword","Otra123!"))))
          .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores.confirmarPassword").exists());
    }
    @Test void historialSeAislaPorPacienteYSeConservaAlCambiarEmail() throws Exception {
        String email=register("citas");String token=login(email,"Prueba123!");
        LocalDate fecha=LocalDate.now().plusDays(3);while(fecha.getDayOfWeek()==DayOfWeek.SUNDAY)fecha=fecha.plusDays(1);
        var body=Map.of("nombre","Prueba","apellido","Angular","dni","10101010","telefono","987654321","email",email,"fecha",fecha.toString(),"hora","10:00","motivo","Revisión");
        mvc.perform(post("/api/citas").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).andExpect(status().isCreated());
        mvc.perform(get("/api/citas/mias").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        String otro=login(register("otro"),"Prueba123!");
        mvc.perform(get("/api/citas/mias").header("Authorization","Bearer "+otro)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(put("/api/perfil").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Prueba\",\"apellido\":\"Angular\",\"email\":\"nuevo.citas@example.com\",\"telefono\":\"987654321\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.requiereLogin").value(true));
        mvc.perform(get("/api/perfil").header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized());
        String nuevo=login("nuevo.citas@example.com","Prueba123!");
        mvc.perform(get("/api/citas/mias").header("Authorization","Bearer "+nuevo)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    }
    @Test void primeraCitaVinculaElPacienteAUnaCuentaGoogleSinPerfilClinico() throws Exception {
        Usuario usuario = new Usuario();
        usuario.setNombre("Google");
        usuario.setApellido("Paciente");
        usuario.setEmail("google.nuevo@example.com");
        usuario.setPassword(passwordEncoder.encode("GoogleTest123!"));
        usuario.getRoles().add(roles.findByNombre("ROLE_USER").orElseThrow());
        usuarios.save(usuario);

        String token = login(usuario.getEmail(), "GoogleTest123!");
        LocalDate fecha = LocalDate.now().plusDays(3);
        while (fecha.getDayOfWeek() == DayOfWeek.SUNDAY) fecha = fecha.plusDays(1);
        var solicitud = Map.of(
            "nombre", "Google", "apellido", "Paciente", "dni", "20202020",
            "telefono", "912345678", "email", usuario.getEmail(),
            "fecha", fecha.toString(), "hora", "10:00", "motivo", "Consulta");

        mvc.perform(post("/api/citas").header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(solicitud)))
            .andExpect(status().isCreated());
        mvc.perform(get("/api/perfil").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.dni").value("20202020"))
            .andExpect(jsonPath("$.telefono").value("912345678"));
        mvc.perform(get("/api/citas/mias").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    }
    @Test void rechazaJwtExpirado() throws Exception {
        Instant now=Instant.now();var claims=JwtClaimsSet.builder().issuer("tudentaria").subject("admin.integration@example.com").issuedAt(now.minusSeconds(600)).expiresAt(now.minusSeconds(300)).build();
        String token=encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),claims)).getTokenValue();
        mvc.perform(get("/api/admin/resumen").header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized());
    }
    @Test void conservaSitioThymeleaf() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(view().name("index"));
        mvc.perform(get("/login")).andExpect(status().isOk()).andExpect(view().name("pages/login"));
    }
    @Test void permitePreflightAngular() throws Exception {
        mvc.perform(options("/api/perfil").header("Origin","http://localhost:4200").header("Access-Control-Request-Method","PUT").header("Access-Control-Request-Headers","authorization,content-type"))
            .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin","http://localhost:4200"));
    }
}

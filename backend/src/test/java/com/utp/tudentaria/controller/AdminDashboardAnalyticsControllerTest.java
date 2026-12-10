package com.utp.tudentaria.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.utp.tudentaria.model.Cita;
import com.utp.tudentaria.model.Doctor;
import com.utp.tudentaria.model.EstadoCita;
import com.utp.tudentaria.model.Paciente;
import com.utp.tudentaria.model.Tratamiento;
import com.utp.tudentaria.repository.CitaRepository;
import com.utp.tudentaria.repository.DoctorRepository;
import com.utp.tudentaria.repository.PacienteRepository;
import com.utp.tudentaria.repository.TratamientoRepository;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "app.admin.email=admin.analytics@example.com",
        "app.admin.password=AnalyticsTest123!",
        "app.seed-demo=false",
        "app.google.client-id="
})
@AutoConfigureMockMvc
class AdminDashboardAnalyticsControllerTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CitaRepository citas;
    @Autowired DoctorRepository doctores;
    @Autowired PacienteRepository pacientes;
    @Autowired TratamientoRepository tratamientos;

    @Test
    void resumeCitasAtendidasYExportaLasSeisHojasConLosMismosFiltros() throws Exception {
        String adminToken = login("admin.analytics@example.com", "AnalyticsTest123!");
        LocalDate fecha = LocalDate.now(ZoneId.of("America/Lima")).minusMonths(1).withDayOfMonth(10);
        Doctor doctora = doctores.save(new Doctor("Dra. Analitica Uno", "General", null));
        Doctor doctor = doctores.save(new Doctor("Dr. Analitica Dos", "General", null));
        Tratamiento limpieza = tratamientos.save(tratamiento("Limpieza analitica", "100.00", "35.00"));
        Tratamiento control = tratamientos.save(tratamiento("Control analitico", "80.00", "20.00"));
        Paciente pacienteUno = pacientes.save(new Paciente("Ana", "Uno", "71000001", "900000001", "ana.uno@example.com"));
        Paciente pacienteDos = pacientes.save(new Paciente("Beto", "Dos", "71000002", "900000002", "beto.dos@example.com"));
        Paciente pacienteTres = pacientes.save(new Paciente("Caro", "Tres", "71000003", "900000003", "caro.tres@example.com"));
        Paciente pacienteCuatro = pacientes.save(new Paciente("Dani", "Cuatro", "71000004", "900000004", "dani.cuatro@example.com"));
        Paciente pacienteCinco = pacientes.save(new Paciente("Eva", "Cinco", "71000005", "900000005", "eva.cinco@example.com"));

        citas.save(cita(pacienteUno, limpieza, doctora, fecha, "10:00", EstadoCita.ACEPTADA));
        citas.save(cita(pacienteUno, limpieza, doctora, fecha, "11:00", EstadoCita.ACEPTADA));
        citas.save(cita(pacienteDos, limpieza, doctor, fecha, "12:00", EstadoCita.ACEPTADA));
        citas.save(cita(pacienteTres, control, null, fecha, "13:00", EstadoCita.PENDIENTE));
        citas.save(cita(pacienteCuatro, null, null, fecha, "14:00", EstadoCita.CANCELADA));
        citas.save(cita(pacienteCinco, null, null, fecha, "09:00", EstadoCita.ACEPTADA));
        citas.save(cita(pacienteDos, limpieza, doctor,
                LocalDate.now(ZoneId.of("America/Lima")), "15:00", EstadoCita.ACEPTADA));

        JsonNode resultado = json.readTree(mvc.perform(get("/api/admin/analitica")
                        .param("desde", fecha.toString()).param("hasta", fecha.toString())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumen.citas").value(6))
                .andExpect(jsonPath("$.resumen.atendidas").value(4))
                .andExpect(jsonPath("$.porMes[0].pacientesUnicos").value(3))
                .andExpect(jsonPath("$.porMes[0].ingresos").value(300.0))
                .andExpect(jsonPath("$.porMes[0].gananciaEstimada").value(195.0))
                .andExpect(jsonPath("$.estados[0].nombre").value("PENDIENTE"))
                .andReturn().getResponse().getContentAsString());
        assertEquals(2, resultado.path("doctores").get(0).path("cantidad").asInt());
        assertEquals(1, resultado.path("doctores").get(1).path("cantidad").asInt());
        assertEquals("Limpieza analitica", resultado.path("tratamientos").get(0).path("nombre").asText());
        assertEquals(3, resultado.path("tratamientos").get(0).path("cantidad").asInt());
        assertEquals(2, resultado.path("tratamientos").get(1).path("cantidad").asInt());

        byte[] excel = mvc.perform(get("/api/admin/analitica/excel")
                        .param("desde", fecha.toString()).param("hasta", fecha.toString())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andReturn().getResponse().getContentAsByteArray();
        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(excel))) {
            assertEquals(6, workbook.getNumberOfSheets());
            assertEquals("Resumen", workbook.getSheetName(0));
            assertEquals("Por mes", workbook.getSheetName(1));
            assertEquals("Estados", workbook.getSheetName(2));
            assertEquals("Tratamientos", workbook.getSheetName(3));
            assertEquals("Doctores", workbook.getSheetName(4));
            assertEquals("Detalle de citas", workbook.getSheetName(5));
            assertEquals(6, workbook.getSheet("Detalle de citas").getLastRowNum());
        }

        String hoy = LocalDate.now(ZoneId.of("America/Lima")).toString();
        mvc.perform(get("/api/admin/analitica").param("desde", hoy).param("hasta", hoy)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumen.atendidas").value(0))
                .andExpect(jsonPath("$.resumen.ingresos").value(0));

        mvc.perform(get("/api/admin/analitica")
                        .param("desde", "2099-01-01").param("hasta", "2099-01-02")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumen.citas").value(0))
                .andExpect(jsonPath("$.porMes").isEmpty());
        mvc.perform(get("/api/admin/resumen").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void restringeAnaliticaAAdministradoresYValidaElRango() throws Exception {
        mvc.perform(get("/api/admin/analitica")).andExpect(status().isUnauthorized());
        String userEmail = register("analytics");
        String userToken = login(userEmail, "Prueba123!");
        mvc.perform(get("/api/admin/analitica").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        String adminToken = login("admin.analytics@example.com", "AnalyticsTest123!");
        mvc.perform(get("/api/admin/analitica")
                        .param("desde", "2026-03-02").param("hasta", "2026-03-01")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
    }

    private String login(String email, String password) throws Exception {
        String response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response).path("accessToken").asText();
    }

    private String register(String suffix) throws Exception {
        String email = suffix + ".analytics@example.com";
        mvc.perform(post("/api/auth/registro").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "nombre", "Prueba", "apellido", "Analitica",
                                "dni", "72000001", "telefono", "900000000", "email", email,
                                "password", "Prueba123!", "confirmarPassword", "Prueba123!"))))
                .andExpect(status().isCreated());
        return email;
    }

    private Tratamiento tratamiento(String nombre, String precio, String costo) {
        Tratamiento tratamiento = new Tratamiento(nombre, null, new BigDecimal(precio), 30);
        tratamiento.setCosto(new BigDecimal(costo));
        return tratamiento;
    }

    private Cita cita(Paciente paciente, Tratamiento tratamiento, Doctor doctor,
                      LocalDate fecha, String hora, EstadoCita estado) {
        Cita cita = new Cita();
        cita.setNombre(paciente.getNombre());
        cita.setApellido(paciente.getApellido());
        cita.setEmail(paciente.getEmail());
        cita.setTelephone(paciente.getTelefono());
        cita.setFecha(fecha);
        cita.setHora(LocalTime.parse(hora));
        cita.setMotivo("Consulta");
        cita.setPaciente(paciente);
        cita.setTratamiento(tratamiento);
        cita.setDoctor(doctor);
        cita.setEstado(estado);
        return cita;
    }
}

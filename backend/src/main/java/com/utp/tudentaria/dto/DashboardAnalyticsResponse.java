package com.utp.tudentaria.dto;

import java.math.BigDecimal;
import java.util.List;

public record DashboardAnalyticsResponse(
        Resumen resumen,
        List<Mes> porMes,
        List<Distribucion> estados,
        List<Distribucion> tratamientos,
        List<Distribucion> doctores) {

    public record Resumen(long citas, long atendidas, BigDecimal ingresos, BigDecimal gananciaEstimada) {}

    public record Mes(String mes, long pacientesUnicos, BigDecimal ingresos, BigDecimal gananciaEstimada) {}

    public record Distribucion(String nombre, long cantidad) {}
}

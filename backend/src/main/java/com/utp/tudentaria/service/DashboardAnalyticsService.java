package com.utp.tudentaria.service;

import com.utp.tudentaria.dto.DashboardAnalyticsResponse;
import com.utp.tudentaria.model.Cita;
import com.utp.tudentaria.model.EstadoCita;
import com.utp.tudentaria.repository.CitaRepository;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

@Service
public class DashboardAnalyticsService {
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private final CitaRepository citas;

    public DashboardAnalyticsService(CitaRepository citas) {
        this.citas = citas;
    }

    @Transactional(readOnly = true)
    public DashboardAnalyticsResponse obtener(LocalDate desde, LocalDate hasta) {
        return calcular(desde, hasta).analitica();
    }

    @Transactional(readOnly = true)
    public byte[] exportarExcel(LocalDate desde, LocalDate hasta) {
        return generarExcel(calcular(desde, hasta));
    }

    private Reporte calcular(LocalDate desde, LocalDate hasta) {
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha Desde no puede ser posterior a Hasta.");
        }

        List<Cita> registros = citas.buscarParaAnalitica(desde, hasta);
        LocalDate hoy = LocalDate.now();
        Map<String, Long> conteoEstados = new LinkedHashMap<>();
        for (EstadoCita estado : EstadoCita.values()) {
            conteoEstados.put(estado.name(), 0L);
        }
        Map<String, Long> conteoTratamientos = new HashMap<>();
        Map<String, Long> conteoDoctores = new HashMap<>();
        Map<YearMonth, MesAtendido> meses = new TreeMap<>();
        List<DetalleCita> detalles = new ArrayList<>(registros.size());
        long atendidas = 0;
        BigDecimal ingresos = ZERO;
        BigDecimal ganancia = ZERO;

        for (Cita cita : registros) {
            String estado = cita.getEstado() == null ? "SIN ESTADO" : cita.getEstado().name();
            conteoEstados.merge(estado, 1L, Long::sum);
            conteoTratamientos.merge(nombreTratamiento(cita), 1L, Long::sum);

            boolean atendida = cita.getEstado() == EstadoCita.ACEPTADA
                    && cita.getFecha() != null
                    && cita.getFecha().isBefore(hoy);
            DetalleCita detalle = detalle(cita, atendida);
            detalles.add(detalle);

            if (!atendida) {
                continue;
            }

            atendidas++;
            ingresos = ingresos.add(detalle.precio());
            ganancia = ganancia.add(detalle.gananciaEstimada());
            conteoDoctores.merge(nombreDoctor(cita), 1L, Long::sum);
            meses.computeIfAbsent(YearMonth.from(cita.getFecha()), ignored -> new MesAtendido())
                    .agregar(identidadPaciente(cita), detalle.ingreso(), detalle.gananciaEstimada());
        }

        List<DashboardAnalyticsResponse.Distribucion> estados = new ArrayList<>();
        for (EstadoCita estado : EstadoCita.values()) {
            estados.add(new DashboardAnalyticsResponse.Distribucion(
                    estado.name(), conteoEstados.getOrDefault(estado.name(), 0L)));
        }
        if (conteoEstados.containsKey("SIN ESTADO")) {
            estados.add(new DashboardAnalyticsResponse.Distribucion(
                    "SIN ESTADO", conteoEstados.get("SIN ESTADO")));
        }

        List<DashboardAnalyticsResponse.Mes> porMes = meses.entrySet().stream()
                .map(entry -> new DashboardAnalyticsResponse.Mes(
                        entry.getKey().toString(),
                        entry.getValue().pacientes.size(),
                        entry.getValue().ingresos,
                        entry.getValue().ganancia))
                .toList();
        DashboardAnalyticsResponse analitica = new DashboardAnalyticsResponse(
                new DashboardAnalyticsResponse.Resumen(registros.size(), atendidas, ingresos, ganancia),
                porMes,
                estados,
                distribuciones(conteoTratamientos),
                distribuciones(conteoDoctores));
        return new Reporte(desde, hasta, analitica, detalles);
    }

    private DetalleCita detalle(Cita cita, boolean atendida) {
        BigDecimal precio = cita.getTratamiento() == null || cita.getTratamiento().getPrecio() == null
                ? ZERO : cita.getTratamiento().getPrecio();
        BigDecimal costo = cita.getTratamiento() == null || cita.getTratamiento().getCosto() == null
                ? ZERO : cita.getTratamiento().getCosto();
        return new DetalleCita(
                cita.getId(),
                cita.getFecha() == null ? "" : cita.getFecha().toString(),
                cita.getHora() == null ? "" : cita.getHora().toString(),
                texto(cita.getNombre()),
                texto(cita.getApellido()),
                texto(cita.getEmail()),
                nombreDoctor(cita),
                nombreTratamiento(cita),
                cita.getEstado() == null ? "SIN ESTADO" : cita.getEstado().name(),
                precio,
                costo,
                atendida ? precio : ZERO,
                atendida ? precio.subtract(costo) : ZERO);
    }

    private String identidadPaciente(Cita cita) {
        if (cita.getPaciente() != null && cita.getPaciente().getId() != null) {
            return "paciente:" + cita.getPaciente().getId();
        }
        if (cita.getEmail() != null && !cita.getEmail().isBlank()) {
            return "email:" + cita.getEmail().trim().toLowerCase(Locale.ROOT);
        }
        return "cita:" + cita.getId();
    }

    private String nombreTratamiento(Cita cita) {
        return cita.getTratamiento() == null || cita.getTratamiento().getNombre() == null
                || cita.getTratamiento().getNombre().isBlank()
                ? "Sin tratamiento" : cita.getTratamiento().getNombre();
    }

    private String nombreDoctor(Cita cita) {
        return cita.getDoctor() == null || cita.getDoctor().getNombre() == null
                || cita.getDoctor().getNombre().isBlank()
                ? "Sin asignar" : cita.getDoctor().getNombre();
    }

    private String texto(String valor) {
        return valor == null ? "" : valor;
    }

    private List<DashboardAnalyticsResponse.Distribucion> distribuciones(Map<String, Long> conteos) {
        return conteos.entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, Long>>comparingLong(Map.Entry::getValue)
                        .reversed().thenComparing(Map.Entry::getKey))
                .map(entry -> new DashboardAnalyticsResponse.Distribucion(entry.getKey(), entry.getValue()))
                .toList();
    }

    private byte[] generarExcel(Reporte reporte) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            CellStyle currencyStyle = workbook.createCellStyle();
            currencyStyle.setDataFormat(workbook.createDataFormat().getFormat("\"S/ \"#,##0.00"));

            Sheet resumen = crearHoja(workbook, headerStyle, "Resumen", "Métrica", "Valor");
            agregarTexto(resumen, 1, 0, "Desde");
            agregarTexto(resumen, 1, 1, reporte.desde() == null ? "Todas" : reporte.desde().toString());
            agregarTexto(resumen, 2, 0, "Hasta");
            agregarTexto(resumen, 2, 1, reporte.hasta() == null ? "Todas" : reporte.hasta().toString());
            agregarTexto(resumen, 3, 0, "Citas");
            agregarNumero(resumen, 3, 1, reporte.analitica().resumen().citas());
            agregarTexto(resumen, 4, 0, "Atendidas");
            agregarNumero(resumen, 4, 1, reporte.analitica().resumen().atendidas());
            agregarTexto(resumen, 5, 0, "Ingresos");
            agregarMoneda(resumen, 5, 1, reporte.analitica().resumen().ingresos(), currencyStyle);
            agregarTexto(resumen, 6, 0, "Ganancia estimada");
            agregarMoneda(resumen, 6, 1, reporte.analitica().resumen().gananciaEstimada(), currencyStyle);

            Sheet porMes = crearHoja(workbook, headerStyle, "Por mes",
                    "Mes", "Pacientes únicos atendidos", "Ingresos", "Ganancia estimada");
            int row = 1;
            for (var item : reporte.analitica().porMes()) {
                Row excelRow = porMes.createRow(row++);
                agregarTexto(excelRow, 0, item.mes());
                agregarNumero(excelRow, 1, item.pacientesUnicos());
                agregarMoneda(excelRow, 2, item.ingresos(), currencyStyle);
                agregarMoneda(excelRow, 3, item.gananciaEstimada(), currencyStyle);
            }

            Sheet estados = crearHoja(workbook, headerStyle, "Estados", "Estado", "Citas");
            row = 1;
            for (var item : reporte.analitica().estados()) {
                Row excelRow = estados.createRow(row++);
                agregarTexto(excelRow, 0, item.nombre());
                agregarNumero(excelRow, 1, item.cantidad());
            }

            Sheet tratamientos = crearHoja(workbook, headerStyle, "Tratamientos", "Tratamiento", "Citas solicitadas");
            row = 1;
            for (var item : reporte.analitica().tratamientos()) {
                Row excelRow = tratamientos.createRow(row++);
                agregarTexto(excelRow, 0, item.nombre());
                agregarNumero(excelRow, 1, item.cantidad());
            }

            Sheet doctores = crearHoja(workbook, headerStyle, "Doctores", "Doctor", "Citas atendidas");
            row = 1;
            for (var item : reporte.analitica().doctores()) {
                Row excelRow = doctores.createRow(row++);
                agregarTexto(excelRow, 0, item.nombre());
                agregarNumero(excelRow, 1, item.cantidad());
            }

            Sheet detalle = crearHoja(workbook, headerStyle, "Detalle de citas",
                    "ID", "Fecha", "Hora", "Nombre", "Apellido", "Correo", "Doctor", "Tratamiento",
                    "Estado", "Precio", "Costo", "Ingreso", "Ganancia estimada");
            row = 1;
            for (DetalleCita item : reporte.detalles()) {
                Row excelRow = detalle.createRow(row++);
                agregarNumero(excelRow, 0, item.id() == null ? 0 : item.id());
                agregarTexto(excelRow, 1, item.fecha());
                agregarTexto(excelRow, 2, item.hora());
                agregarTexto(excelRow, 3, item.nombre());
                agregarTexto(excelRow, 4, item.apellido());
                agregarTexto(excelRow, 5, item.email());
                agregarTexto(excelRow, 6, item.doctor());
                agregarTexto(excelRow, 7, item.tratamiento());
                agregarTexto(excelRow, 8, item.estado());
                agregarMoneda(excelRow, 9, item.precio(), currencyStyle);
                agregarMoneda(excelRow, 10, item.costo(), currencyStyle);
                agregarMoneda(excelRow, 11, item.ingreso(), currencyStyle);
                agregarMoneda(excelRow, 12, item.gananciaEstimada(), currencyStyle);
            }

            for (Sheet sheet : workbook) {
                for (int column = 0; column < sheet.getRow(0).getLastCellNum(); column++) {
                    sheet.autoSizeColumn(column);
                }
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo generar el archivo Excel de analítica.", e);
        }
    }

    private Sheet crearHoja(Workbook workbook, CellStyle headerStyle, String nombre, String... encabezados) {
        Sheet sheet = workbook.createSheet(nombre);
        Row header = sheet.createRow(0);
        for (int column = 0; column < encabezados.length; column++) {
            Cell cell = header.createCell(column);
            cell.setCellValue(encabezados[column]);
            cell.setCellStyle(headerStyle);
        }
        return sheet;
    }

    private void agregarTexto(Sheet sheet, int row, int column, String value) {
        agregarTexto(sheet.createRow(row), column, value);
    }

    private void agregarTexto(Row row, int column, String value) {
        row.createCell(column).setCellValue(value == null ? "" : value);
    }

    private void agregarNumero(Sheet sheet, int row, int column, long value) {
        agregarNumero(sheet.createRow(row), column, value);
    }

    private void agregarNumero(Row row, int column, long value) {
        row.createCell(column).setCellValue(value);
    }

    private void agregarMoneda(Sheet sheet, int row, int column, BigDecimal value, CellStyle style) {
        agregarMoneda(sheet.createRow(row), column, value, style);
    }

    private void agregarMoneda(Row row, int column, BigDecimal value, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue((value == null ? ZERO : value).doubleValue());
        cell.setCellStyle(style);
    }

    private static class MesAtendido {
        private final Set<String> pacientes = new HashSet<>();
        private BigDecimal ingresos = ZERO;
        private BigDecimal ganancia = ZERO;

        private void agregar(String paciente, BigDecimal ingreso, BigDecimal gananciaEstimada) {
            pacientes.add(paciente);
            ingresos = ingresos.add(ingreso);
            ganancia = ganancia.add(gananciaEstimada);
        }
    }

    private record Reporte(LocalDate desde, LocalDate hasta, DashboardAnalyticsResponse analitica,
                          List<DetalleCita> detalles) {}

    private record DetalleCita(Integer id, String fecha, String hora, String nombre, String apellido,
                               String email, String doctor, String tratamiento, String estado,
                               BigDecimal precio, BigDecimal costo, BigDecimal ingreso,
                               BigDecimal gananciaEstimada) {}
}

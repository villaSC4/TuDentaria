import { AfterViewInit, Component, ElementRef, OnDestroy, ViewChild, inject, signal } from "@angular/core";
import { CommonModule } from "@angular/common";
import { RouterLink } from "@angular/router";
import { Chart, registerables } from "chart.js";
import { finalize } from "rxjs";
import { ApiService } from "../../core/api.service";
import { DashboardAnalyticsResponse } from "../../core/models";

Chart.register(...registerables);

@Component({
  selector: "app-dashboard",
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: "./dashboard.html",
})
export class DashboardComponent implements AfterViewInit, OnDestroy {
  private api = inject(ApiService);
  resumen = signal<Partial<Record<string, number>>>({});
  analitica = signal<DashboardAnalyticsResponse | null>(null);
  error = signal("");
  cargando = signal(true);
  cargandoAnalitica = signal(false);
  descargando = signal(false);
  desde = signal("");
  hasta = signal("");

  @ViewChild("pacientesPorMesCanvas") private pacientesPorMesCanvas?: ElementRef<HTMLCanvasElement>;
  @ViewChild("estadosCanvas") private estadosCanvas?: ElementRef<HTMLCanvasElement>;
  @ViewChild("tratamientosCanvas") private tratamientosCanvas?: ElementRef<HTMLCanvasElement>;
  @ViewChild("doctoresCanvas") private doctoresCanvas?: ElementRef<HTMLCanvasElement>;
  @ViewChild("finanzasCanvas") private finanzasCanvas?: ElementRef<HTMLCanvasElement>;

  private charts: { destroy(): void }[] = [];
  private readonly formatoMoneda = new Intl.NumberFormat("es-PE", {
    style: "currency",
    currency: "PEN",
  });

  constructor() {
    this.api.resumen().subscribe({
      next: (resumen) => {
        this.resumen.set(resumen);
        this.cargando.set(false);
      },
      error: () => {
        this.error.set("No se pudo cargar el resumen.");
        this.cargando.set(false);
      },
    });
  }

  ngAfterViewInit() {
    this.cargarAnalitica();
  }

  ngOnDestroy() {
    this.destruirGraficas();
  }

  cambiarDesde(event: Event) {
    this.desde.set((event.target as HTMLInputElement).value);
  }

  cambiarHasta(event: Event) {
    this.hasta.set((event.target as HTMLInputElement).value);
  }

  aplicarFiltros() {
    this.cargarAnalitica();
  }

  limpiarFiltros() {
    this.desde.set("");
    this.hasta.set("");
    this.cargarAnalitica();
  }

  descargarExcel() {
    if (!this.validarFechas()) {
      return;
    }

    this.descargando.set(true);
    this.error.set("");
    this.api
      .exportarAnalitica(this.filtros())
      .pipe(finalize(() => this.descargando.set(false)))
      .subscribe({
        next: (archivo) => {
          const url = URL.createObjectURL(archivo);
          const enlace = document.createElement("a");
          enlace.href = url;
          enlace.download = "tudentaria-analitica.xlsx";
          enlace.click();
          setTimeout(() => URL.revokeObjectURL(url), 1000);
        },
        error: () => this.error.set("No se pudo descargar el archivo Excel."),
      });
  }

  private cargarAnalitica() {
    if (!this.validarFechas()) {
      return;
    }

    this.cargandoAnalitica.set(true);
    this.error.set("");
    this.api
      .analitica(this.filtros())
      .pipe(finalize(() => this.cargandoAnalitica.set(false)))
      .subscribe({
        next: (datos) => {
          this.analitica.set(datos);
          this.actualizarGraficas(datos);
        },
        error: () => this.error.set("No se pudieron cargar las métricas del Dashboard."),
      });
  }

  private validarFechas(): boolean {
    if (this.desde() && this.hasta() && this.desde() > this.hasta()) {
      this.error.set("La fecha Desde no puede ser posterior a Hasta.");
      return false;
    }
    return true;
  }

  private filtros(): { desde?: string; hasta?: string } {
    return {
      ...(this.desde() ? { desde: this.desde() } : {}),
      ...(this.hasta() ? { hasta: this.hasta() } : {}),
    };
  }

  private actualizarGraficas(datos: DashboardAnalyticsResponse) {
    this.destruirGraficas();

    if (
      !this.pacientesPorMesCanvas ||
      !this.estadosCanvas ||
      !this.tratamientosCanvas ||
      !this.doctoresCanvas ||
      !this.finanzasCanvas
    ) {
      return;
    }

    this.charts = [
      new Chart(this.pacientesPorMesCanvas.nativeElement, {
        type: "line",
        data: {
          labels: datos.porMes.map((item) => item.mes),
          datasets: [
            {
              label: "Pacientes únicos atendidos",
              data: datos.porMes.map((item) => item.pacientesUnicos),
              borderColor: "#0d6efd",
              backgroundColor: "rgba(13, 110, 253, 0.15)",
              fill: true,
              tension: 0.25,
            },
          ],
        },
        options: this.opcionesConteo(),
      }),
      new Chart(this.estadosCanvas.nativeElement, {
        type: "doughnut",
        data: {
          labels: datos.estados.map((item) => item.nombre),
          datasets: [
            {
              data: datos.estados.map((item) => item.cantidad),
              backgroundColor: ["#f0ad4e", "#198754", "#dc3545", "#6c757d"],
            },
          ],
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          plugins: { legend: { position: "bottom" } },
        },
      }),
      new Chart(this.tratamientosCanvas.nativeElement, {
        type: "bar",
        data: {
          labels: datos.tratamientos.map((item) => item.nombre),
          datasets: [
            {
              label: "Citas solicitadas",
              data: datos.tratamientos.map((item) => item.cantidad),
              backgroundColor: "#20c997",
            },
          ],
        },
        options: {
          ...this.opcionesConteo(),
          indexAxis: "y",
          scales: { x: { beginAtZero: true, ticks: { precision: 0 } } },
        },
      }),
      new Chart(this.doctoresCanvas.nativeElement, {
        type: "bar",
        data: {
          labels: datos.doctores.map((item) => item.nombre),
          datasets: [
            {
              label: "Citas atendidas",
              data: datos.doctores.map((item) => item.cantidad),
              backgroundColor: "#6f42c1",
            },
          ],
        },
        options: this.opcionesConteo(),
      }),
      new Chart(this.finanzasCanvas.nativeElement, {
        type: "bar",
        data: {
          labels: datos.porMes.map((item) => item.mes),
          datasets: [
            {
              label: "Ingresos",
              data: datos.porMes.map((item) => item.ingresos),
              backgroundColor: "#0d6efd",
            },
            {
              label: "Ganancia estimada",
              data: datos.porMes.map((item) => item.gananciaEstimada),
              backgroundColor: "#198754",
            },
          ],
        },
        options: {
          ...this.opcionesConteo(),
          plugins: {
            legend: { position: "bottom" },
            tooltip: {
              callbacks: {
                label: (context) =>
                  `${context.dataset.label}: ${this.formatoMoneda.format(Number(context.parsed.y))}`,
              },
            },
          },
          scales: {
            x: { beginAtZero: true },
            y: {
              beginAtZero: true,
              ticks: {
                callback: (value) => this.formatoMoneda.format(Number(value)),
              },
            },
          },
        },
      }),
    ];
  }

  private opcionesConteo() {
    return {
      responsive: true,
      maintainAspectRatio: false,
      plugins: { legend: { position: "bottom" as const } },
      scales: { y: { beginAtZero: true, ticks: { precision: 0 } } },
    };
  }

  private destruirGraficas() {
    this.charts.forEach((chart) => chart.destroy());
    this.charts = [];
  }
}

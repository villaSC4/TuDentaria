package com.utp.tudentaria.repository;

import com.utp.tudentaria.model.Cita;
import com.utp.tudentaria.model.EstadoCita;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Repository
public interface CitaRepository extends JpaRepository<Cita, Integer> {

    List<Cita> findByPacienteIdOrderByFechaDescHoraDesc(Integer pacienteId);

    long countByEstado(EstadoCita estado);

    List<Cita> findByEmail(String email);

    List<Cita> findAllByOrderByFechaDescHoraDesc();

    @Query("""
            select c from Cita c
            left join fetch c.paciente
            left join fetch c.doctor
            left join fetch c.tratamiento
            where (:desde is null or c.fecha >= :desde)
              and (:hasta is null or c.fecha <= :hasta)
            order by c.fecha, c.hora
            """)
    List<Cita> buscarParaAnalitica(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);

    /** ¿El doctor ya tiene una cita (no cancelada) en ese día y hora? */
    boolean existsByDoctorIdAndFechaAndHoraAndEstadoNot(Integer doctorId, LocalDate fecha, LocalTime hora, EstadoCita estado);

    boolean existsByPaciente_Id(Integer pacienteId);
}
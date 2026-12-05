package com.utp.tudentaria.repository;

import com.utp.tudentaria.model.Doctor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DoctorRepository extends JpaRepository<Doctor, Integer> {
    boolean existsByEspecialidadObj_Id(Integer especialidadId);
}
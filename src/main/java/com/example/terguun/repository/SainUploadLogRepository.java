package com.example.terguun.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.example.terguun.model.SainUploadLog;

public interface SainUploadLogRepository extends JpaRepository<SainUploadLog, Long> {

    /**
     * Анхны илгээлтийн цаг (амжилттай эсэхээс үл хамаарна). "Нийлүүлэх мэдээлэл" жагсаалтын эхлэх цэгийг
     * эндээс тооцно. Хэзээ ч илгээгээгүй бол null.
     */
    @Query("SELECT MIN(l.uploadedOn) FROM SainUploadLog l")
    LocalDateTime findFirstUploadedOn();

    List<SainUploadLog> findTop200ByOrderByUploadedOnDesc();

    /** "Илгээлтийн лог" хуудсанд: [from, to) хугацааны илгээлтүүд, шинэ нь эхэндээ. */
    List<SainUploadLog> findByUploadedOnGreaterThanEqualAndUploadedOnLessThanOrderByUploadedOnDesc(
            LocalDateTime from, LocalDateTime to);
}

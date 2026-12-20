package com.example.terguun.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.terguun.model.SainUploadLog;

public interface SainUploadLogRepository extends JpaRepository<SainUploadLog, Long> {

    /**
     * Анхны илгээлтийн цаг (амжилттай эсэхээс үл хамаарна). "Нийлүүлэх мэдээлэл" жагсаалтын эхлэх цэгийг
     * эндээс тооцно. Хэзээ ч илгээгээгүй бол null.
     */
    @Query("SELECT MIN(l.uploadedOn) FROM SainUploadLog l")
    LocalDateTime findFirstUploadedOn();

    /**
     * Өгөгдсөн харилцагчдаас ЗМС рүү дор хаяж нэг удаа амжилттай илгээгдсэнүүд. Ийм харилцагч ЗМС-д
     * бүртгэлтэй тул дараагийн илгээлтэд action = update явна.
     */
    @Query("SELECT DISTINCT l.clientId FROM SainUploadLog l WHERE l.success = true AND l.clientId IN :clientIds")
    List<String> findRegisteredClientIds(@Param("clientIds") Collection<String> clientIds);

    /** Өгөгдсөн данснуудын амжилттай илгээлтүүд: аль төлөлт ЗМС рүү очсоныг тооцоход хэрэглэнэ. */
    List<SainUploadLog> findBySuccessTrueAndAccountIdIn(Collection<String> accountIds);

    List<SainUploadLog> findTop200ByOrderByUploadedOnDesc();

    /** "Илгээлтийн лог" хуудсанд: [from, to) хугацааны илгээлтүүд, шинэ нь эхэндээ. */
    List<SainUploadLog> findByUploadedOnGreaterThanEqualAndUploadedOnLessThanOrderByUploadedOnDesc(
            LocalDateTime from, LocalDateTime to);
}

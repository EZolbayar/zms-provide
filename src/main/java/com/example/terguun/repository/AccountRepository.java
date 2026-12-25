package com.example.terguun.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.terguun.model.Account;

public interface AccountRepository extends JpaRepository<Account, String> {

    List<Account> findByClientId(String clientId);

    /** Олон харилцагчийн дансыг нэг асуулгаар татна (N+1-ээс сэргийлнэ). */
    List<Account> findByClientIdIn(Collection<String> clientIds);

    // Доорх гурван асуулга "Нийлүүлэх мэдээлэл" жагсаалтыг бүрдүүлнэ. Тухайн өөрчлөлтийг ЗМС рүү амжилттай
    // илгээсэн бүртгэл TBSAINUPLOADLOG-д байвал мөр гарахгүй (нөхцөлийг асуулга бүрээс харна уу). Илгээгдээгүй мөр нь
    // хугацаа өнгөрсөн ч жагсаалтад үлдэнэ. Шүүлтийг SQL дотор хийснээр дансны тоо хэчнээн өссөн ч
    // IN (...) жагсаалт SQL Server-ийн 2100 параметрийн хязгаарт хүрэхгүй.

    /** Илгээгээгүй шинэ зээл: createdOn нь since-ээс хойш. */
    @Query("SELECT a FROM Account a WHERE a.createdOn > :since AND NOT EXISTS ("
            + "SELECT l.logId FROM SainUploadLog l WHERE l.accountId = a.accountId "
            + "AND l.changeType = :changeType AND l.success = true)")
    List<Account> findPendingNewLoans(@Param("since") LocalDateTime since, @Param("changeType") String changeType);

    /**
     * Илгээгээгүй хаагдсан зээл: since-ээс хойш хаагдсан, төлөв нь хаагдсан ("C"), үлдэгдэл 0.
     *
     * Banker-ийн spLoanRepayment зээл хаахдаа STATUSDATE-ийг бичдэг ч MODIFIEDON-ыг хөдөлгөдөггүй (түүнийг
     * өдөр, сарын хаалт шинэчилдэг) тул хоёуланг нь шалгана.
     *
     * Хаалтыг аль хэдийн ЗМС-д мэдэгдсэн бол мөр гарахгүй: CLOSED_LOAN амжилттай илгээгдсэн, эсвэл өөр төрлийн
     * илгээлт (ж: нээгээд хаасан зээлийг NEW_LOAN-оор бүтнээр нь илгээсэн) 0 үлдэгдэлтэй амжилттай болсон.
     * ACCOUNTBALANCE хоосон хуучин бүртгэлд MODIFIEDON-оор харьцуулна. Хаагдсан зээлийг дахин хаах update ЗМС-д DBE1005 алдаа өгч мөр гацна.
     */
    @Query("SELECT a FROM Account a WHERE (a.modifiedOn > :since OR a.statusDate > :since) "
            + "AND a.accountStatus = :accountStatus AND a.balance = 0 AND NOT EXISTS ("
            + "SELECT l.logId FROM SainUploadLog l WHERE l.accountId = a.accountId "
            + "AND l.changeType = :changeType AND l.success = true) AND NOT EXISTS ("
            + "SELECT l.logId FROM SainUploadLog l WHERE l.accountId = a.accountId AND l.success = true "
            + "AND (l.accountBalance = 0 OR (l.accountBalance IS NULL "
            + "AND COALESCE(l.accountModifiedOn, l.uploadedOn) >= a.modifiedOn)))")
    List<Account> findPendingClosedLoans(@Param("since") LocalDateTime since,
            @Param("accountStatus") String accountStatus, @Param("changeType") String changeType);

    /**
     * MODIFIEDON-оор илэрсэн өөрчлөлт. Banker төлөлт бүртгэхдээ MODIFIEDON-ыг хөдөлгөдөггүй тул энэ дангаараа
     * хангалтгүй: шинэ төлөлтийг RecentlyDataService гүйлгээнээс (LoanRepaymentRepository) нэмж олно.
     *
     * Нөхцөл: modifiedOn нь since-ээс хойш, данс нээгдсэнийхээ дараа өөрчлөгдсөн
     * (modifiedOn > createdOn), төлөв нь идэвхтэй бөгөөд үлдэгдэл үлдсэн. Зээл олгосон үеийн анхны бичилт
     * (modifiedOn = createdOn) болон бүрэн хаагдсан зээл энд орохгүй.
     *
     * Эргэн төлөлт давтагддаг тул данс сүүлд илгээснээс хойш дахин өөрчлөгдсөн бол мөр дахин гарна.
     * Аль ч төрлийн амжилттай илгээлт тооцогдоно: NEW_LOAN нь дансны тухайн үеийн үлдэгдэл, төлөлтийг бүтнээр
     * нь илгээдэг. Харьцуулалтад илгээх үеийн дансны MODIFIEDON (ACCOUNTMODIFIEDON)-ийг ашигладаг: payload
     * угсарсны дараа, илгээж дуусахаас өмнө орсон төлөлт ингэснээр алдагдахгүй. Хуучин бүртгэлд энэ багана
     * хоосон бол илгээсэн цагийг (UPLOADEDON) ашиглана.
     */
    @Query("SELECT a FROM Account a WHERE a.modifiedOn > :since AND a.modifiedOn > a.createdOn "
            + "AND a.accountStatus = :accountStatus AND a.balance > 0 AND NOT EXISTS ("
            + "SELECT l.logId FROM SainUploadLog l WHERE l.accountId = a.accountId AND l.success = true "
            + "AND COALESCE(l.accountModifiedOn, l.uploadedOn) >= a.modifiedOn)")
    List<Account> findPendingRepayments(@Param("since") LocalDateTime since,
            @Param("accountStatus") String accountStatus);
}

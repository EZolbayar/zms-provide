package com.example.terguun.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.example.terguun.dto.sain.CustomerData;
import com.example.terguun.dto.sain.CustomerUpdateData;
import com.example.terguun.dto.sain.EntityData;

/**
 * Нэг мөрийн ЗМС payload. TBCUSTOMERS.CLIENTTYPE-аас хамаарч иргэн (/upload-citizen) эсвэл хуулийн
 * этгээд (/upload-entity) аль нэг нь бөглөгдөнө. Хамт яваа таних талбарууд нь илгээсний дараа
 * TBSAINUPLOADLOG-д бүртгэл бичихэд хэрэглэгдэнэ.
 *
 * Зээлдэгчийг хоёр хэлбэрээр бэлдэнэ: ЗМС-д шинээр бүртгэх бүтэн мэдээлэл (citizen/entity, action = add) ба
 * бүртгэлтэй зээлдэгчийн зөвхөн өөрчлөлт (update, action = update). Аль нь явахыг SainUploadService
 * илгээх үедээ шийднэ: ЗМС-д бүртгэлтэй гэдэг нь мэдэгдэж байвал update, үгүй бол add, add нь RTE1000
 * ("Тухайн зээлдэгч бүртгэгдсэн байна") буцаавал update.
 *
 * @param update             бүртгэлтэй зээлдэгчид илгээх хэлбэр. Гараар татсан урсгалд null (зөвхөн add).
 * @param customerRegistered өмнө нь ЗМС рүү амжилттай илгээгдсэн харилцагч эсэх (TBSAINUPLOADLOG-оос).
 * @param accountBalance     илгээх үеийн TBACCOUNTS.BALANCE. Дараагийн илгээлтэд аль төлөлт шинэ болохыг
 *                           эндээс тооцно.
 * @param buildError         payload угсарч чадаагүй шалтгаан (ж: харилцагч бүртгэлгүй). Ийм мөрийг ЗМС рүү илгээхгүй,
 *                           зөвхөн амжилтгүй гэж бүртгэнэ. Хэвийн мөрөнд null.
 */
public record SainUploadPayload(
        CustomerData citizen,
        EntityData entity,
        CustomerUpdateData update,
        boolean customerRegistered,
        String clientId,
        String accountId,
        String changeType,
        String customerType,
        LocalDateTime accountModifiedOn,
        BigDecimal accountBalance,
        String buildError) {

    /** Гараар татаж илгээх урсгалд (POST /api/upload-citizen) таних мэдээлэл байхгүй. */
    public static SainUploadPayload ofCitizen(CustomerData citizen) {
        return new SainUploadPayload(citizen, null, null, false, null, null, null, null, null, null, null);
    }

    /** Илгээх боломжгүй мөр: багцын бусад мөрийг зогсоохгүйгээр шалтгааныг нь хариунд буцаана. */
    public static SainUploadPayload failed(String clientId, String accountId, String changeType, String buildError) {
        return new SainUploadPayload(null, null, null, false, clientId, accountId, changeType, null, null, null,
                buildError);
    }

    public boolean isEntity() {
        return entity != null;
    }

    /** Update хэлбэрээр илгээх боломжтой эсэх. */
    public boolean canUpdate() {
        return update != null;
    }

    /** customer_data массивын ганц элемент: update бол update хэлбэр, үгүй бол бүтэн add хэлбэр. */
    public Object customerData(boolean asUpdate) {
        if (asUpdate) {
            return update;
        }
        return isEntity() ? entity : citizen;
    }
}

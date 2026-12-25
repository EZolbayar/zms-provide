package com.example.terguun.dto.sain;

import java.math.BigDecimal;
import java.math.RoundingMode;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

/**
 * Мөнгөн дүн, ханш, хүүг ЗМС-ийн шаарддаг "таслалаас хойш 2 оронтой" хэлбэрээр, текстээр бичнэ (ж: "2000000.00").
 *
 * "Иргэний мэдээлэл илгээх" дэлгэц payload-ыг browser-оор дамжуулж буцааж илгээдэг. JSON тоогоор явуулахад
 * JavaScript 2000000.00-г 2000000 болгож, ЗМС LIE1008, LIE1024 (invalid.match) алдаа өгдөг байв.
 * xml_to_json_documentation-ийн жишээнд ч дүнгүүд "0.00" гэж текстээр байгаа.
 */
public class AmountSerializer extends ValueSerializer<BigDecimal> {

    @Override
    public void serialize(BigDecimal value, JsonGenerator gen, SerializationContext ctxt) {
        gen.writeString(value.setScale(2, RoundingMode.HALF_UP).toPlainString());
    }
}

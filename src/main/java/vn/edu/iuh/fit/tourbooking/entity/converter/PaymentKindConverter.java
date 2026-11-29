package vn.edu.iuh.fit.tourbooking.entity.converter;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import vn.edu.iuh.fit.tourbooking.entity.PaymentKind;

@Converter(autoApply = true)
// Chuyển đổi PaymentKind <-> chuỗi lưu trong CSDL (thay cho @Enumerated, tránh sinh CHECK constraint).
public class PaymentKindConverter implements AttributeConverter<PaymentKind, String> {

    @Override
    public String convertToDatabaseColumn(PaymentKind attribute) {
        return attribute == null ? null : attribute.name();
    }

    @Override
    public PaymentKind convertToEntityAttribute(String dbData) {
        return dbData == null ? null : PaymentKind.valueOf(dbData.trim());
    }
}

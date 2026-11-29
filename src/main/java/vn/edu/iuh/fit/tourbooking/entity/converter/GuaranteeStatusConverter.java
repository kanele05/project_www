package vn.edu.iuh.fit.tourbooking.entity.converter;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import vn.edu.iuh.fit.tourbooking.entity.GuaranteeStatus;

@Converter(autoApply = true)
// Chuyển đổi GuaranteeStatus <-> chuỗi lưu trong CSDL (thay cho @Enumerated, tránh sinh CHECK constraint).
public class GuaranteeStatusConverter implements AttributeConverter<GuaranteeStatus, String> {

    @Override
    public String convertToDatabaseColumn(GuaranteeStatus attribute) {
        return attribute == null ? null : attribute.name();
    }

    @Override
    public GuaranteeStatus convertToEntityAttribute(String dbData) {
        return dbData == null ? null : GuaranteeStatus.valueOf(dbData.trim());
    }
}

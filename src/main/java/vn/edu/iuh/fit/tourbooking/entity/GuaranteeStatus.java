package vn.edu.iuh.fit.tourbooking.entity;

// Trạng thái gom khách của một lịch khởi hành có ngưỡng tối thiểu: đang gom, chắc chắn khởi hành, hoặc huỷ do thiếu khách.
public enum GuaranteeStatus {

    GATHERING("Đang gom khách", "warning"),

    GUARANTEED("Chắc chắn khởi hành", "success"),

    UNDERFILLED("Huỷ do không đủ khách", "secondary");

    private final String displayName;

    private final String badgeClass;

    GuaranteeStatus(String displayName, String badgeClass) {
        this.displayName = displayName;
        this.badgeClass = badgeClass;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getBadgeClass() {
        return badgeClass;
    }

    public String getMessageKey() {
        return "guarantee.status." + name();
    }

    // Đã chốt (khởi hành hoặc huỷ) nên khoá không cho đổi ngưỡng nữa.
    public boolean isLocked() {
        return this != GATHERING;
    }
}

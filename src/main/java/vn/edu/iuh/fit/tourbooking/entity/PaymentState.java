package vn.edu.iuh.fit.tourbooking.entity;

// Tình trạng thanh toán suy ra của đơn (không lưu): chưa thanh toán, đã cọc, đã trả đủ, đã hoàn tiền.
public enum PaymentState {

    UNPAID("Chưa thanh toán", "warning"),

    DEPOSIT_PAID("Đã cọc", "info"),

    FULLY_PAID("Đã thanh toán đủ", "success"),

    REFUNDED("Đã hoàn tiền", "secondary");

    private final String displayName;

    private final String badgeClass;

    PaymentState(String displayName, String badgeClass) {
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
        return "payment.state." + name();
    }
}

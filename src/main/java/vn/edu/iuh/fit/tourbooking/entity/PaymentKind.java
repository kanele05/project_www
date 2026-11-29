package vn.edu.iuh.fit.tourbooking.entity;

// Loại khoản thanh toán: trả đủ, đặt cọc, phần còn lại, hoặc dòng hoàn tiền.
public enum PaymentKind {

    FULL("Trả đủ"),

    DEPOSIT("Đặt cọc"),

    BALANCE("Phần còn lại"),

    REFUND("Hoàn tiền");

    private final String displayName;

    PaymentKind(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getMessageKey() {
        return "payment.kind." + name();
    }
}

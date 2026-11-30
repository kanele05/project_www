package vn.edu.iuh.fit.tourbooking.ai;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import vn.edu.iuh.fit.tourbooking.config.AppProperties;
import vn.edu.iuh.fit.tourbooking.entity.GuaranteeStatus;
import vn.edu.iuh.fit.tourbooking.entity.Tour;
import vn.edu.iuh.fit.tourbooking.entity.TourDeparture;
import vn.edu.iuh.fit.tourbooking.exception.BusinessRuleException;
import vn.edu.iuh.fit.tourbooking.service.CartService;
import vn.edu.iuh.fit.tourbooking.service.TourService;
import vn.edu.iuh.fit.tourbooking.service.TrackingService;
import vn.edu.iuh.fit.tourbooking.session.CartItem;
import vn.edu.iuh.fit.tourbooking.util.MessageHelper;

import java.time.LocalDate;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
// Công cụ cho chatbot gọi (Tool Calling): tìm tour, xem lịch khởi hành còn chỗ, thêm vào giỏ. Không có công cụ thanh toán/đặt tour.
public class TourTools {

    public static final String CTX_SESSION = "session";
    public static final String CTX_USER_ID = "userId";

    private static final int MAX_RESULTS = 5;

    public record TourBrief(Long id, String name, String destination, String duration,
                            long priceFromVnd, String summary, String url) {
    }

    // Một lịch khởi hành rút gọn cho mô hình: chỗ, giá, tình trạng gom khách và điều kiện đặt cọc (mọi số liệu tính sẵn bằng Java).
    public record DepartureBrief(Long departureId, String date, int seatsLeft,
                                 long priceAdultVnd, long priceChildVnd,
                                 String guaranteeStatus, Integer minParticipants, int bookedSeats,
                                 int missingToGuarantee, String guaranteeDeadline, Boolean guaranteedIfYouBook,
                                 boolean depositAvailable, int depositPercent, int depositMinDays, String balanceDueDate) {
    }

    private final SemanticSearchService searchService;
    private final TourService tourService;
    private final CartService cartService;
    private final TrackingService trackingService;
    private final MessageHelper messages;
    private final AppProperties props;

    @Tool(description = "Tìm tour phù hợp nhu cầu của khách theo ý nghĩa (biển, núi, gia đình, nghỉ dưỡng, ngân sách...). "
            + "Trả về tối đa 5 tour kèm id, giá từ và đường dẫn.")
    public List<TourBrief> searchTours(
            @ToolParam(description = "Mô tả nhu cầu bằng tiếng Việt, ví dụ: biển yên tĩnh cho gia đình") String query,
            @ToolParam(required = false, description = "Giá tối đa theo đồng (VND), bỏ trống nếu khách không nói giá") Long maxPriceVnd) {
        return searchService.searchList(query, maxPriceVnd, MAX_RESULTS).stream()
                .map(TourTools::toBrief)
                .toList();
    }

    @Tool(description = "Lấy các lịch khởi hành còn chỗ của một tour: id lịch, ngày đi, số chỗ còn, giá người lớn và trẻ em, "
            + "tình trạng gom khách (đã đặt/tối thiểu, còn thiếu, hạn chốt) và điều kiện đặt cọc. "
            + "Khách nói số người thì truyền guests để chỉ lấy lịch đủ chỗ. Luôn gọi công cụ này trước khi nói về ngày đi hoặc số chỗ.")
    public List<DepartureBrief> getDepartures(
            @ToolParam(description = "Id của tour (lấy từ searchTours)") Long tourId,
            @ToolParam(required = false, description = "Tổng số khách của nhóm, gồm cả trẻ em; bỏ trống nếu khách chưa nói") Integer guests) {
        boolean hasGuests = guests != null && guests >= 1;
        return tourService.findBookableDepartures(tourId).stream()
                .filter(d -> !hasGuests || d.getAvailableSeats() >= guests)
                .limit(6)
                .map(d -> toBrief(d, hasGuests ? guests : null))
                .toList();
    }

    @Tool(description = "Thêm một lịch khởi hành vào giỏ hàng của khách. CHỈ gọi sau khi khách đã nói rõ đồng ý và đã chọn "
            + "lịch khởi hành cùng số người lớn, trẻ em. Công cụ này không thanh toán; khách tự vào Giỏ hàng để đặt tour.")
    public String addToCart(
            @ToolParam(description = "Id lịch khởi hành lấy từ getDepartures") Long departureId,
            @ToolParam(description = "Số người lớn, tối thiểu 1") int adults,
            @ToolParam(description = "Số trẻ em, có thể là 0") int children,
            ToolContext toolContext) {
        Object session = toolContext.getContext().get(CTX_SESSION);
        if (!(session instanceof HttpSession httpSession)) {
            return "Không thêm được vì không xác định được giỏ hàng của khách.";
        }
        try {
            CartItem item = cartService.addByDeparture(httpSession, departureId, adults, children);
            Object userId = toolContext.getContext().get(CTX_USER_ID);
            trackingService.recordAddToCart(httpSession.getId(),
                    userId instanceof Long id ? id : null, item.getTourId(), item.getDepartureId());
            return "Đã thêm vào giỏ: " + item.getTourName() + " (" + item.getNumAdults() + " người lớn, "
                    + item.getNumChildren() + " trẻ em). Khách vào trang Giỏ hàng để kiểm tra và thanh toán.";
        } catch (BusinessRuleException e) {
            return "Không thêm được: " + messages.of(e);
        }
    }

    // Dựng DepartureBrief từ entity + cấu hình, không chạm quan hệ LAZY (công cụ chạy ngoài giao dịch).
    private DepartureBrief toBrief(TourDeparture d, Integer guests) {
        var booking = props.booking();
        boolean threshold = d.hasThreshold();
        boolean gathering = threshold && d.getGuaranteeStatus() != GuaranteeStatus.GUARANTEED;
        String status = !threshold ? "không áp dụng" : gathering ? "đang gom khách" : "chắc chắn khởi hành";
        int booked = d.getBookedSeats();
        int missing = gathering ? Math.max(0, d.getMinParticipants() - booked) : 0;
        Boolean guaranteedIfYouBook = guests == null ? null : gathering && missing > 0 && missing <= guests;
        boolean deposit = !d.getDepartureDate().isBefore(LocalDate.now().plusDays(booking.depositMinDays()));
        return new DepartureBrief(d.getId(), d.getDepartureDate().toString(), d.getAvailableSeats(),
                d.getPriceAdult().longValue(), d.getPriceChild().longValue(),
                status, threshold ? d.getMinParticipants() : null, booked, missing,
                threshold ? d.guaranteeDeadline(booking.guaranteeDaysBefore()).toString() : null,
                guaranteedIfYouBook, deposit, booking.depositPercent(), booking.depositMinDays(),
                deposit ? d.getDepartureDate().minusDays(booking.balanceDueDaysBefore()).toString() : null);
    }

    static TourBrief toBrief(Tour tour) {
        return new TourBrief(tour.getId(), tour.getName(), tour.getDestination(), tour.getDurationText(),
                tour.getBasePrice().longValue(), tour.getShortDescription(),
                "/tours/" + tour.getId() + "/" + tour.getSlug());
    }
}

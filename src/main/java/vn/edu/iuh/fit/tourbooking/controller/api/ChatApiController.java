package vn.edu.iuh.fit.tourbooking.controller.api;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.iuh.fit.tourbooking.ai.AiChatService;
import vn.edu.iuh.fit.tourbooking.dto.form.ChatRequest;
import vn.edu.iuh.fit.tourbooking.dto.view.ChatReply;
import vn.edu.iuh.fit.tourbooking.security.CustomUserDetails;

@RestController
@Tag(name = "Trợ lý AI", description = "Khung chat Trợ lý tour dùng Gemini; không có khoá API thì AI tắt và trả 503.")
@RequestMapping("/api/chat")
@RequiredArgsConstructor
// REST cho khung chat "Trợ lý tour": nhận một tin nhắn, trả câu trả lời; AI tắt thì trả 503 kèm câu thân thiện.
public class ChatApiController {

    private final AiChatService chatService;

    @Operation(summary = "Gửi một tin nhắn cho trợ lý")
    @ApiResponse(responseCode = "200", description = "Câu trả lời của trợ lý")
    @ApiResponse(responseCode = "400", description = "Tin nhắn rỗng hoặc dài quá 2000 ký tự")
    @ApiResponse(responseCode = "403", description = "Thiếu hoặc sai header X-CSRF-TOKEN")
    @ApiResponse(responseCode = "429", description = "Gửi quá nhanh, vượt giới hạn tần suất")
    @ApiResponse(responseCode = "503", description = "AI đang tắt (chưa cấu hình GEMINI_API_KEY)")
    @PostMapping
    public ChatReply ask(@Valid @RequestBody ChatRequest request, HttpSession session,
                         @AuthenticationPrincipal CustomUserDetails principal) {
        return new ChatReply(chatService.reply(request.message(), session,
                principal == null ? null : principal.getId()));
    }
}

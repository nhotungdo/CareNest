package com.carenest.backend.dto.request;

import com.carenest.backend.enums.FeedbackCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FeedbackCreateRequest(
        @NotBlank(message = "Nội dung góp ý không được để trống")
        @Size(max = 2000, message = "Nội dung góp ý tối đa 2000 ký tự")
        String content,
        FeedbackCategory category) {
}

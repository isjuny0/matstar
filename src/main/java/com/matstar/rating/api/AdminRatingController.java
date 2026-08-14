package com.matstar.rating.api;

import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import com.matstar.rating.service.AdminRatingService;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/ratings")
@Validated
@RequiredArgsConstructor
public class AdminRatingController {

    private final AdminRatingService adminRatingService;

    @DeleteMapping("/{ratingId}")
    public ResponseDto<Void> deleteRating(@Positive @PathVariable Long ratingId) {
        adminRatingService.deleteRating(ratingId);
        return ResponseDto.ofSuccess(SuccessMessage.DELETE_SUCCESS);
    }
}

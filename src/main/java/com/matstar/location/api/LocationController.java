package com.matstar.location.api;

import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import com.matstar.location.api.dto.LocationSearchResponse;
import com.matstar.location.service.LocationSearchService;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/locations")
@Validated
@RequiredArgsConstructor
public class LocationController {

    private final LocationSearchService locationSearchService;

    @GetMapping("/search")
    public ResponseDto<List<LocationSearchResponse>> search(
            @RequestParam @NotBlank String query,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                locationSearchService.search(query, latitude, longitude)
        );
    }
}

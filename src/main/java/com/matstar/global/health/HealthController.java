package com.matstar.global.health;

import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;

@RestController
@RequestMapping("/api/health")
public class HealthController {

    @GetMapping
    public ResponseDto<HealthResponse> health() {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                new HealthResponse("UP", OffsetDateTime.now())
        );
    }

    public record HealthResponse(
            String status,
            OffsetDateTime checkedAt
    ) {
    }
}


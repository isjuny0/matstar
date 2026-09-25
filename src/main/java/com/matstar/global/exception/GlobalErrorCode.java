package com.matstar.global.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum GlobalErrorCode implements ErrorCode {
    BAD_REQUEST(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "잘못된 요청입니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "인증이 필요합니다."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "FORBIDDEN", "접근 권한이 없습니다."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "NOT_FOUND", "리소스를 찾을 수 없습니다."),
    INVITE_LINK_EXPIRED(HttpStatus.GONE, "INVITE_LINK_EXPIRED", "초대 링크가 만료되었습니다."),
    INVITE_LINK_EXHAUSTED(HttpStatus.GONE, "INVITE_LINK_EXHAUSTED", "초대 링크 사용 횟수를 초과했습니다."),
    INVITE_LINK_REVOKED(HttpStatus.GONE, "INVITE_LINK_REVOKED", "초대 링크가 철회되었습니다."),
    OWN_INVITE_LINK(HttpStatus.BAD_REQUEST, "OWN_INVITE_LINK", "내 초대 링크는 수락할 수 없습니다."),
    DUPLICATE_RATING(HttpStatus.CONFLICT, "DUPLICATE_RATING", "이미 해당 식당에 평점을 등록했습니다."),
    DUPLICATE_PROHIBITED_WORD(HttpStatus.CONFLICT, "DUPLICATE_PROHIBITED_WORD", "이미 등록된 금칙어입니다."),
    PROHIBITED_REVIEW(HttpStatus.BAD_REQUEST, "PROHIBITED_REVIEW", "리뷰에 사용할 수 없는 표현이 포함되어 있습니다."),
    APPLE_DISPLAY_NAME_REQUIRED(HttpStatus.BAD_REQUEST, "APPLE_DISPLAY_NAME_REQUIRED", "맛스타에서 사용할 닉네임을 입력해주세요."),
    APPLE_AUTHORIZATION_CODE_REQUIRED(HttpStatus.BAD_REQUEST, "APPLE_AUTHORIZATION_CODE_REQUIRED", "Apple 인증 코드를 전달해주세요."),
    APPLE_REFRESH_TOKEN_REQUIRED(HttpStatus.BAD_GATEWAY, "APPLE_REFRESH_TOKEN_REQUIRED", "Apple 연결 정보를 받지 못했습니다. iPhone 설정에서 맛스타의 'Apple로 로그인' 사용을 중단한 뒤 다시 시도해 주세요."),
    CONFLICT(HttpStatus.CONFLICT, "CONFLICT", "충돌이 발생했습니다."),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR", "서버 내부 오류가 발생했습니다.");

    private final HttpStatus httpStatus;
    private final String errorCode;
    private final String message;
}

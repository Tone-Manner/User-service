package com.textrefiner.userservice.exception;

import com.textrefiner.userservice.dto.ErrorResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@Slf4j
@RestControllerAdvice // 유저 서비스의 모든 컨트롤러에서 발생하는 에러를 여기서 감시
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    // 예상하지 못한 오류는 내부 메시지를 노출하지 않고 로그로만 남긴다
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception e) {
        log.error("처리하지 못한 예외", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR.value(), "서버 내부 오류가 발생했습니다."));
    }

    // 입력값 검증 실패: 첫 번째 메시지를 전달
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String message = ex.getBindingResult().getAllErrors().get(0).getDefaultMessage();
        return handleExceptionInternal(ex, new ErrorResponse(status.value(), message), headers, status, request);
    }

    // 헤더 누락, 없는 주소, 지원하지 않는 메서드 등 스프링 MVC 표준 예외도 같은 형식으로 응답
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        // 직렬화 실패처럼 부모 클래스가 처리하는 5xx도 원인을 남긴다
        if (status.is5xxServerError()) {
            log.error("처리하지 못한 예외", ex);
        }
        Object response = body instanceof ErrorResponse ? body : new ErrorResponse(status.value(), defaultMessage(status));
        return new ResponseEntity<>(response, headers, status);
    }

    private static String defaultMessage(HttpStatusCode status) {
        return switch (status.value()) {
            case 404 -> "요청하신 주소를 찾을 수 없습니다.";
            case 405 -> "지원하지 않는 요청 방식입니다.";
            case 415 -> "지원하지 않는 Content-Type입니다.";
            default -> status.is4xxClientError() ? "요청 형식이 올바르지 않습니다." : "서버 내부 오류가 발생했습니다.";
        };
    }
}

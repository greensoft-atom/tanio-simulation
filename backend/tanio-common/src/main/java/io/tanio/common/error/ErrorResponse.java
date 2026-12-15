package io.tanio.common.error;

import io.tanio.common.web.RequestIdFilter;
import lombok.Value;

/** The only error format of all services: {"error": {"code": "...", "message": "...", "requestId": "..."}}. */
@Value
public class ErrorResponse {

    Detail error;

    @Value
    public static class Detail {
        String code;
        String message;
        String requestId;
    }

    public static ErrorResponse of(String code, String message) {
        return new ErrorResponse(new Detail(code, message, RequestIdFilter.currentId()));
    }
}

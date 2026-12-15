package io.tanio.common.error;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** An expected refusal, for example "username already taken". The client gets the status and the code. */
@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
}

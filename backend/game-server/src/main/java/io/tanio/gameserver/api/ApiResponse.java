package io.tanio.gameserver.api;

import lombok.Value;

/** An HTTP answer of the internal API: status and a JSON body. */
@Value
public class ApiResponse {
    int status;
    byte[] body;
}

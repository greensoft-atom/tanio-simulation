package io.tanio.identity.account.application;

import java.util.List;
import lombok.Value;

/** The answer of GET /auth/sessions. */
@Value
public class MyDevices {

    /** The session of this request: "this device" in the list. */
    Long currentSessionId;
    List<AccountDetails.Session> sessions;
}

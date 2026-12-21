package io.tanio.common.admin;

import lombok.Value;

/**
 * Who changes something, from where and why. It's the first parameter of every admin method that changes something,
 * and it can't exist without a reason.
 */
@Value
public class AdminCall {

    Long adminId;
    String ip;
    String reason;

    public AdminCall(Long adminId, String ip, String reason) {
        if (reason == null || reason.trim().isEmpty()) {
            throw new IllegalArgumentException("An admin action needs a reason");
        }
        this.adminId = adminId;
        this.ip = ip;
        this.reason = reason.trim();
    }
}

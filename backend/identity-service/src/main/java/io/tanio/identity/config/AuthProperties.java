package io.tanio.identity.config;

import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

/** The settings "tanio.auth" in application.yml. */
@Getter
@Setter
@ConfigurationProperties("tanio.auth")
public class AuthProperties {

    private Resource privateKey;
    private Duration accessTokenTime;
    private Duration refreshTokenTime;
    private Duration refreshRepeatTime;
    private int maxFailedLogins;
    private int maxFailedLoginsPerIp;
    private Duration lockTime;
    /** Logged in on more devices: the oldest one ends. So one account can't fill the table. */
    private int maxSessions = 20;
}

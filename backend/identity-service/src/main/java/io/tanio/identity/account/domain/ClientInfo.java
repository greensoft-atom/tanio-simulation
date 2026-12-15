package io.tanio.identity.account.domain;

import lombok.Value;

/** From where and with which app version somebody logs in. */
@Value
public class ClientInfo {

    String version;
    String device;
    String ip;
}

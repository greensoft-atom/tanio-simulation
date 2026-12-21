package io.tanio.common.events;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import lombok.Value;

/** identity → player: a new account. The account id is the aggregate id of the event, more isn't needed. */
@Value
@JsonSerialize // otherwise Jackson refuses a class without fields
public class AccountRegistered {
}

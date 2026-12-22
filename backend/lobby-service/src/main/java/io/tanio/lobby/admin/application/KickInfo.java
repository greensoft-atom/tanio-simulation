package io.tanio.lobby.admin.application;

import java.util.List;
import lombok.Value;

/** The answer of a kick. */
@Value
public class KickInfo {
    long accountId;
    boolean found;
    List<Integer> foundOn;
    /** Nodes that are up but didn't answer: try again. */
    List<Integer> failedOn;
}

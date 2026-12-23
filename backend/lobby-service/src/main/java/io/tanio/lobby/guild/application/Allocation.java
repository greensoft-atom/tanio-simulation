package io.tanio.lobby.guild.application;

import lombok.Value;

/** Blue gems of the treasury for one member, as the leader asked. */
@Value
public class Allocation {
    long accountId;
    long amount;
}

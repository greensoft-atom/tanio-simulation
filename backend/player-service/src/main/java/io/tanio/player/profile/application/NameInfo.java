package io.tanio.player.profile.application;

import io.tanio.player.profile.domain.Player;
import java.time.Instant;
import lombok.Value;

/** The answer of PUT /me/nickname. */
@Value
public class NameInfo {

    String nickname;
    /** Always 4 digits. The client shows nickname#tag. */
    String tag;
    /** When the nickname can be changed again. Empty = now. */
    Instant nextNicknameChange;

    static NameInfo of(Player player, Instant nextChange) {
        return new NameInfo(player.getNickname(), player.tagText(), nextChange);
    }
}

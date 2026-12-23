package io.tanio.lobby.guild.application;

import io.tanio.common.events.ResultRecorded;
import io.tanio.lobby.guild.domain.Guild;
import java.util.Arrays;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Guild exp from the lives of members (guild.md §2, §7, D154): in a team mode, exp-per-kill (1) for each kill of another player's
 * tank, and exp-per-win (10) for the final life of a qualified match that the member's team won (D171). Bots don't count: they are
 * easy to farm. The guild id comes from the ticket; the exp counts only if the player is still a member of that guild when the
 * result arrives.
 */
@Service
@RequiredArgsConstructor
public class GuildExp {

    private final Guilds guilds;
    private final GuildSettings settings;

    /** Part of the transaction of the event inbox, so a result counts once. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void result(long accountId, ResultRecorded result) {
        Long guildId = result.getGuildId();
        if (guildId == null || !Arrays.asList(GuildSettings.EXP_MODES).contains(result.getMode())) {
            return;
        }
        long gained = (long) Math.max(0, result.getKills()) * settings.expPerKill() + (result.qualifiedWin() ? settings.expPerWin() : 0);
        if (gained <= 0) {
            return;
        }
        if (!guilds.members.guildIdOf(accountId).filter(guildId::equals).isPresent()) {
            return; // not a member any more: no lock needed
        }
        Guild guild = guilds.guilds.lockById(guildId).filter(Guild::isActive).orElse(null);
        if (guild == null || !stillMember(accountId, guildId)) {
            return; // the first read of the row, after the lock: a kick that was just committed counts
        }
        if (guild.addExp(gained, guilds.levels::expToNext)) {
            guilds.cardEvents.guildChanged(guild);
            guilds.updated(guild);
        }
    }

    private boolean stillMember(long accountId, long guildId) {
        return guilds.members.findById(accountId).filter(m -> m.getGuildId() == guildId).isPresent();
    }
}

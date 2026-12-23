package io.tanio.lobby.guild.application;

import io.tanio.common.data.Settings;
import java.time.Duration;
import java.util.function.IntSupplier;
import org.springframework.stereotype.Component;

/**
 * The numbers of guild.md §1 to §3. The ten that an admin may change are rows of the table setting (seen after at most 60 s);
 * the others are fixed here, because changing them later would need more than a number.
 */
@Component
public class GuildSettings {

    public static final int MAX_VICES = 2;
    public static final Duration REQUEST_LIFETIME = Duration.ofDays(7);
    public static final int MAX_OPEN_REQUESTS = 5;
    /** A request or invite repeated within this time notifies nobody again (join and cancel in a loop). */
    public static final Duration NOTICE_QUIET = Duration.ofHours(1);
    public static final Duration COOLDOWN = Duration.ofHours(24);
    /** A leader not seen this long may lose the lead to the longest-serving vice (guild.md §1). */
    public static final Duration CLAIM_AFTER = Duration.ofDays(14);
    /** The modes whose kills give guild exp (guild.md §2): the team modes. */
    public static final String[] EXP_MODES = {"TEAMS2", "TEAMS4", "TAG", "DOMINATION"};
    /** Broadcasts of the leader and the vices: one per guild in this time (guild.md §4). */
    public static final Duration BROADCAST_EVERY = Duration.ofSeconds(10);

    private final IntSupplier createBlue;
    private final IntSupplier createLevel;
    private final IntSupplier expPerKill;
    private final IntSupplier expPerWin;
    private final IntSupplier treasuryBluePerMember;
    private final IntSupplier treasuryBluePerKill;
    private final IntSupplier treasuryMinMembers;
    private final IntSupplier treasuryDailyCap;
    private final IntSupplier treasuryMemberHours;
    private final IntSupplier payoutDailyCap;

    public GuildSettings(Settings settings) {
        createBlue = settings.number("guild.create-blue");
        createLevel = settings.number("guild.create-level");
        expPerKill = settings.number("guild.exp-per-kill");
        expPerWin = settings.number("guild.exp-per-win");
        treasuryBluePerMember = settings.number("guild.treasury-blue-per-member");
        treasuryBluePerKill = settings.number("guild.treasury-blue-per-kill");
        treasuryMinMembers = settings.number("guild.treasury-min-members");
        treasuryDailyCap = settings.number("guild.treasury-daily-cap");
        treasuryMemberHours = settings.number("guild.treasury-member-hours");
        payoutDailyCap = settings.number("guild.payout-daily-cap");
    }

    /** The fee of a new guild in blue gems (500). */
    public int createBlue() {
        return createBlue.getAsInt();
    }

    /** The player level needed to create a guild (10). */
    public int createLevel() {
        return createLevel.getAsInt();
    }

    /** Guild exp per kill of a member in a team mode (1). */
    public int expPerKill() {
        return expPerKill.getAsInt();
    }

    /** Guild exp per qualified match win of a member (10, D171). */
    public int expPerWin() {
        return expPerWin.getAsInt();
    }

    /** Treasury income per winning member of a match (20, guild.md §3). */
    public int treasuryBluePerMember() {
        return treasuryBluePerMember.getAsInt();
    }

    /** And per kill of those members (1). */
    public int treasuryBluePerKill() {
        return treasuryBluePerKill.getAsInt();
    }

    /** Winning members of one guild needed in a match for an income (2): one player alone earns nothing for the guild. */
    public int treasuryMinMembers() {
        return treasuryMinMembers.getAsInt();
    }

    /** Income from matches per guild and game day (1,000). */
    public int treasuryDailyCap() {
        return treasuryDailyCap.getAsInt();
    }

    /** A member this long earns for the treasury and may get payouts (24 h): no gems for a player who just joined. */
    public Duration treasuryMemberTime() {
        return Duration.ofHours(treasuryMemberHours.getAsInt());
    }

    /** Blue gems that an account may get from payouts per game day, from all guilds (1,000). */
    public int payoutDailyCap() {
        return payoutDailyCap.getAsInt();
    }
}

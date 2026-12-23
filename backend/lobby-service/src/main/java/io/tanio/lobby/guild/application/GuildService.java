package io.tanio.lobby.guild.application;

import io.tanio.common.data.LikePattern;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.lobby.game.application.GameNodes;
import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.guild.domain.GuildInvite;
import io.tanio.lobby.guild.domain.GuildJoinRequest;
import io.tanio.lobby.guild.domain.GuildMember;
import io.tanio.lobby.guild.domain.GuildRole;
import io.tanio.lobby.guild.domain.JoinPolicy;
import io.tanio.lobby.social.application.CardInfo;
import io.tanio.lobby.social.application.FriendService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * My guild, guild cards and search, and what the leader and the vices do (guild.md §1, D154): settings, roles, leave and kick,
 * transfer, the claim, disband. Joining is in {@link GuildJoins}, creating in {@link GuildCreation}. Every change locks the guild
 * first (database.md §5).
 */
@Service
@RequiredArgsConstructor
public class GuildService {

    private static final int SEARCH_ROWS = 20;

    private final Guilds guilds;
    private final FriendService friends;
    private final GameNodes nodes;
    private final PresenceLookup presence;
    private final GuildTreasury treasury;
    private final GuildRatings ratings;
    private final GuildChallenges challenges;
    private final Transactions transactions;

    /** My guild with members, roles and presence; requests and invites only for the leader and the vices. */
    public MyGuild mine(long me) {
        return transactions.run(() -> {
            GuildMember member = guilds.members.findById(me).orElseThrow(Guilds::none);
            Guild guild = guilds.guilds.findById(member.getGuildId()).orElseThrow(Guilds::none);
            return details(guild, member);
        });
    }

    /** An active guild. */
    public GuildCard card(long guildId) {
        return guilds.card(guilds.guilds.findById(guildId).filter(Guild::isActive).orElseThrow(Guilds::guildNotFound));
    }

    /** Active guilds whose name or tag starts so (2 or more characters), or the biggest without a query; at most 20. */
    public List<GuildCard> search(String query) {
        String text = query == null ? "" : query.trim();
        if (text.length() == 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "query: at least 2 characters, or none");
        }
        return guilds.guilds.search(LikePattern.startingWith(text), PageRequest.of(0, SEARCH_ROWS)).stream().map(guilds::card)
                .collect(Collectors.toList());
    }

    /** By the leader. @param policy null: unchanged @param minLevel null: unchanged */
    public GuildCard settings(long me, JoinPolicy policy, Integer minLevel) {
        return transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeader(mine.getMember());
            Guild guild = mine.getGuild();
            guild.settings(policy == null ? guild.getJoinPolicy() : policy, minLevel == null ? guild.getMinLevelToJoin() : minLevel);
            guilds.updated(mine.getGuild());
            return guilds.card(mine.getGuild());
        });
    }

    /** The leader makes a member a vice (at most 2) or a vice a member. */
    public void setRole(long me, long accountId, GuildRole role) {
        if (role == GuildRole.LEADER) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "role: VICE or MEMBER; a new leader: POST /social/guild/transfer");
        }
        transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeader(mine.getMember());
            GuildMember target = guilds.memberOf(mine.getGuild(), accountId);
            if (target.getRole() == GuildRole.LEADER || target.getRole() == role) {
                return; // the leader stays leader; the same role again changes nothing
            }
            if (role == GuildRole.VICE && guilds.members.countByGuildIdAndRole(mine.getGuild().getId(), GuildRole.VICE) >= GuildSettings.MAX_VICES) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_VICE_LIMIT", "A guild has at most " + GuildSettings.MAX_VICES + " vices");
            }
            target.setRole(role);
            guilds.updated(mine.getGuild(), accountId);
        });
    }

    /**
     * Leaves the guild: 24 h before another one. The leader must first give the lead to someone else; a leader who is alone
     * disbands the guild by leaving.
     */
    public void leave(long me) {
        transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guild guild = mine.getGuild();
            if (mine.getMember().getRole() == GuildRole.LEADER) {
                if (guild.getMemberCount() > 1) {
                    throw new ApiException(HttpStatus.CONFLICT, "GUILD_LEADER_MUST_TRANSFER", "Give the lead to another member first");
                }
                checkTreasuryEmpty(guild);
                disband(guild);
                return;
            }
            guilds.removeMember(guild, mine.getMember(), true);
        });
    }

    /** The leader kicks anybody, a vice only members. The kicked player waits 24 h and gets notify GUILD_KICKED. */
    public void kick(long me, long accountId) {
        if (me == accountId) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "To leave: POST /social/guild/leave");
        }
        transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeads(mine.getMember());
            GuildMember target = guilds.memberOf(mine.getGuild(), accountId);
            if (target.getRole() == GuildRole.LEADER || mine.getMember().getRole() == GuildRole.VICE && target.getRole() == GuildRole.VICE) {
                throw Guilds.notAllowed("A vice can kick only members");
            }
            guilds.removeMember(mine.getGuild(), target, true);
            guilds.notify(accountId, "GUILD_KICKED", Collections.singletonMap("guildId", mine.getGuild().getId()));
        });
    }

    /** The leader gives the lead to a member or vice, and becomes a vice (a member if there are 2 vices already). */
    public void transfer(long me, long accountId) {
        transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeader(mine.getMember());
            if (accountId == me) {
                return;
            }
            changeLeader(mine.getGuild(), mine.getMember(), guilds.memberOf(mine.getGuild(), accountId));
        });
    }

    /**
     * The lead after 14 days without the leader (not seen in the lobby, not in a game): any vice can take it; without vices, any
     * member (D154). The old leader becomes a member.
     */
    public void claim(long me) {
        transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guild guild = mine.getGuild();
            GuildMember claimer = mine.getMember();
            if (claimer.getRole() == GuildRole.LEADER) {
                return;
            }
            if (claimer.getRole() == GuildRole.MEMBER && guilds.members.countByGuildIdAndRole(guild.getId(), GuildRole.VICE) > 0) {
                throw Guilds.notAllowed("A vice can claim the lead");
            }
            GuildMember leader = guilds.memberOf(guild, guild.getLeaderId());
            Instant seen = guilds.cards.lastSeen(leader.getAccountId()).orElse(leader.getJoinedAt());
            if (seen.isAfter(guilds.now().minus(GuildSettings.CLAIM_AFTER)) || nodes.place(leader.getAccountId()).isPresent()) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_LEADER_ACTIVE",
                        "The leader was here less than " + GuildSettings.CLAIM_AFTER.toDays() + " days ago");
            }
            leader.setRole(GuildRole.MEMBER);
            claimer.setRole(GuildRole.LEADER);
            guild.newLeader(me);
            guilds.updated(guild, me, leader.getAccountId());
        });
    }

    /** By the leader, when no other member is left (guild.md §1). Name and tag are free again; no 24 h wait. */
    public void disband(long me) {
        transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeader(mine.getMember());
            if (mine.getGuild().getMemberCount() > 1) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_NOT_EMPTY", "Only a guild without other members can be disbanded");
            }
            checkTreasuryEmpty(mine.getGuild());
            disband(mine.getGuild());
        });
    }

    // ---------------------------------------------------------------- for admins (administration.md §4.5)

    /** Every status: by id, or name or tag starting so; at most 50, the newest first. */
    public List<GuildAdminInfo> adminSearch(String query) {
        String text = query == null ? "" : query.trim();
        List<Guild> found = new ArrayList<>();
        if (text.matches("\\d{1,18}")) {
            guilds.guilds.findById(Long.parseLong(text)).ifPresent(found::add);
        }
        found.addAll(guilds.guilds.searchAll(LikePattern.startingWith(text), PageRequest.of(0, 50)));
        return found.stream().distinct().limit(50).map(g -> GuildAdminInfo.of(g, guilds.levels.memberCap(g.getLevel()), null,
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList())).collect(Collectors.toList());
    }

    /** The guild with all members (also hidden ones), open requests and invites. */
    public GuildAdminInfo adminDetails(long guildId) {
        return transactions.run(() -> {
            Guild g = guilds.guilds.findById(guildId).orElseThrow(Guilds::guildNotFound);
            Instant now = guilds.now();
            List<GuildAdminInfo.Member> members = guilds.membersOf(guildId).stream()
                    .map(m -> new GuildAdminInfo.Member(m.getAccountId(), m.getRole(), m.getJoinedAt())).collect(Collectors.toList());
            List<GuildAdminInfo.Open> requests = guilds.requests.findByGuildIdAndExpiresAtAfterOrderById(guildId, now).stream()
                    .map(r -> new GuildAdminInfo.Open(r.getId(), r.getAccountId(), r.getCreatedAt(), r.getExpiresAt())).collect(Collectors.toList());
            List<GuildAdminInfo.Open> invites = guilds.invites.findByGuildIdAndExpiresAtAfterOrderById(guildId, now).stream()
                    .map(i -> new GuildAdminInfo.Open(i.getId(), i.getAccountId(), i.getCreatedAt(), i.getExpiresAt())).collect(Collectors.toList());
            GuildRatings.Standing war = ratings.standing(guildId, ratings.season(now));
            return GuildAdminInfo.of(g, guilds.levels.memberCap(g.getLevel()), war, members, requests, invites);
        });
    }

    /**
     * A bad name or tag: an admin replaces it (the rules of the format, not the blocked words). Inside the admin's transaction, as
     * its first read (Guilds.lockMine says why).
     *
     * @return the guild before the change, for the audit
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public GuildAdminInfo adminRename(long guildId, String name, String tag) {
        Guild guild = guilds.lockActive(guildId);
        GuildAdminInfo before = GuildAdminInfo.of(guild, guilds.levels.memberCap(guild.getLevel()), null, Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList());
        String newName = name == null ? guild.getName() : name;
        String newTag = tag == null ? guild.getTag() : tag;
        GuildNames.check(newName, newTag);
        if (guilds.guilds.existsByNameAndIdNot(newName, guildId)) {
            throw GuildCreation.nameTaken();
        }
        if (guilds.guilds.existsByTagAndIdNot(newTag, guildId)) {
            throw GuildCreation.tagTaken();
        }
        guild.rename(newName, newTag);
        guilds.guilds.saveAndFlush(guild);
        guilds.cardEvents.guildChanged(guild);
        guilds.updated(guild);
        return before;
    }

    /**
     * Sends a guild to player-service and ranking again (D173), an active one with its members; its own transaction per guild.
     *
     * @return the number of members; 0 for a disbanded guild, −1 for one that is gone or CREATING
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int adminSendCards(long guildId) {
        Guild guild = guilds.guilds.lockById(guildId).filter(g -> !g.isCreating()).orElse(null);
        if (guild == null) {
            return -1;
        }
        List<Long> members = guild.isActive()
                ? guilds.membersOf(guildId).stream().map(GuildMember::getAccountId).collect(Collectors.toList())
                : Collections.emptyList();
        guilds.cardEvents.sendAgain(guild, members);
        return members.size();
    }

    /** The ids of the guilds with copies (active and disbanded) after this one, at most :limit. */
    public List<Long> cardIdsAfter(long afterId, int limit) {
        return guilds.guilds.cardIdsAfter(afterId, PageRequest.of(0, limit));
    }

    /**
     * Sends "in no guild" again for the next players after this account who joined or left a guild since step 4f and are in no active
     * guild now (D173). Their cards are locked, the lower id first, so no join can come in between; a member of an active guild is
     * left to {@link #adminSendCards}.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public LeaversSent adminSendLeavers(long afterAccountId, int limit) {
        Map<Long, Long> versions = guilds.cards.lockGuildVersionsAfter(afterAccountId, limit);
        int sent = 0;
        Long last = null;
        for (Map.Entry<Long, Long> e : versions.entrySet()) {
            last = e.getKey();
            boolean inActiveGuild = guilds.members.guildIdOf(e.getKey()).flatMap(guilds.guilds::findById).filter(Guild::isActive)
                    .isPresent();
            if (!inActiveGuild) {
                guilds.cardEvents.leftAgain(e.getKey(), e.getValue());
                sent++;
            }
        }
        return new LeaversSent(versions.size() < limit ? null : last, sent);
    }

    /** One page of {@link #adminSendLeavers}. */
    @Value
    public static class LeaversSent {
        /** Null: no more players. */
        Long lastAccountId;
        int sent;
    }

    /** An admin makes a member the leader; the old leader becomes a vice or a member, as with a transfer. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void adminLeader(long guildId, long accountId) {
        Guild guild = guilds.lockActive(guildId);
        GuildMember target = guilds.memberOf(guild, accountId);
        if (target.getRole() != GuildRole.LEADER || guild.getLeaderId() != accountId) {
            GuildMember old = guilds.members.findById(guild.getLeaderId()).filter(m -> m.getGuildId() == guildId).orElse(null);
            changeLeader(guild, old, target); // also when the leader's row is missing (a repair)
        }
    }

    /**
     * An admin ends a guild with all its members; they can join another guild at once. A guild that waits for its fee (CREATING) is
     * removed: the admin checks the player's wallet history first and gives a taken fee back (operations.md, runbooks).
     *
     * @return true if it was removed (CREATING), false if disbanded
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean adminDisband(long guildId) {
        Guild guild = guilds.guilds.lockById(guildId).filter(g -> g.isActive() || g.isCreating()).orElseThrow(Guilds::guildNotFound);
        if (guild.isCreating()) {
            guilds.members.findById(guild.getLeaderId()).filter(m -> m.getGuildId() == guildId).ifPresent(guilds.members::delete);
            guilds.updated(guild, guild.getLeaderId());
            guilds.guilds.delete(guild);
            return true;
        }
        disband(guild);
        return false;
    }

    /**
     * The account was deleted (identity): it leaves its guild without a wait. A leader passes the lead to the longest-serving vice,
     * else to the longest-serving member (guild.md §6); the last member's guild is disbanded; a guild still CREATING is removed.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void accountDeleted(long accountId) {
        guilds.requests.deleteOf(accountId);
        guilds.invites.deleteOf(accountId);
        Long guildId = guilds.members.guildIdOf(accountId).orElse(null); // only the id before the lock (Guilds.lockMine says why)
        if (guildId == null) {
            return;
        }
        Guild guild = guilds.guilds.lockById(guildId).orElseThrow(IllegalStateException::new);
        GuildMember member = guilds.members.findById(accountId).orElse(null);
        if (member == null || member.getGuildId() != guild.getId()) {
            return;
        }
        if (guild.isCreating()) {
            guilds.members.delete(member);
            guilds.guilds.delete(guild); // its fee, if it was taken, belonged to the deleted account
            return;
        }
        if (guild.getMemberCount() <= 1) {
            disband(guild);
            return;
        }
        guilds.removeMember(guild, member, false);
        if (member.getRole() == GuildRole.LEADER) {
            List<GuildMember> rest = guilds.membersOf(guild.getId());
            GuildMember next = rest.stream().filter(m -> m.getRole() == GuildRole.VICE).findFirst().orElse(rest.get(0));
            next.setRole(GuildRole.LEADER);
            guild.newLeader(next.getAccountId());
            guilds.updated(guild, next.getAccountId());
        }
    }

    /** @param oldLeader null: the leader's row is missing (an admin repairs it) */
    private void changeLeader(Guild guild, GuildMember oldLeader, GuildMember newLeader) {
        boolean wasVice = newLeader.getRole() == GuildRole.VICE;
        long vices = guilds.members.countByGuildIdAndRole(guild.getId(), GuildRole.VICE) - (wasVice ? 1 : 0);
        newLeader.setRole(GuildRole.LEADER);
        guild.newLeader(newLeader.getAccountId());
        if (oldLeader == null || oldLeader == newLeader) {
            guilds.updated(guild, newLeader.getAccountId());
            return;
        }
        oldLeader.setRole(vices < GuildSettings.MAX_VICES ? GuildRole.VICE : GuildRole.MEMBER);
        guilds.updated(guild, oldLeader.getAccountId(), newLeader.getAccountId());
    }

    /**
     * All members leave without a wait; open requests and invites go, pending challenges are cancelled; name and tag are free
     * again. By the leader (its treasury is empty already), an admin or a deleted account: what is left in the treasury is written
     * off.
     */
    private void disband(Guild guild) {
        treasury.writeOff(guild);
        List<GuildMember> all = guilds.membersOf(guild.getId());
        guilds.members.deleteAll(all);
        guilds.requests.deleteOfGuild(guild.getId());
        guilds.invites.deleteOfGuild(guild.getId());
        challenges.guildGone(guild.getId());
        guild.disband(guilds.now());
        guilds.guilds.saveAndFlush(guild);
        List<Long> accounts = all.stream().map(GuildMember::getAccountId).collect(Collectors.toList());
        guilds.cardEvents.membershipChanged(accounts, null);
        guilds.cardEvents.guildChanged(guild);
        guilds.updated(guild, accounts.toArray(new Long[0]));
    }

    /** The leader's own end of the guild: the gems of the treasury must be paid out first (the leader may pay itself, D164). */
    private static void checkTreasuryEmpty(Guild guild) {
        if (guild.getTreasuryBlue() > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "GUILD_TREASURY_NOT_EMPTY", "Pay out the " + guild.getTreasuryBlue()
                    + " blue gems of the treasury first");
        }
    }

    private MyGuild details(Guild guild, GuildMember me) {
        List<GuildMember> all = guilds.membersOf(guild.getId());
        Map<Long, CardInfo> cards = guilds.cards.visible(all.stream().map(GuildMember::getAccountId).collect(Collectors.toList()));
        Set<Long> blocked = friends.blockedEitherWay(me.getAccountId());
        List<Long> shown = all.stream().map(GuildMember::getAccountId).filter(id -> !blocked.contains(id)).collect(Collectors.toList());
        Map<Long, Object> status = presence.of(shown);
        List<MyGuild.Member> members = new ArrayList<>();
        for (GuildMember m : all) {
            CardInfo card = cards.getOrDefault(m.getAccountId(), CardInfo.unknown(m.getAccountId()));
            members.add(new MyGuild.Member(card, m.getRole(), m.getJoinedAt(), status.get(m.getAccountId())));
        }
        List<MyGuild.Request> requests = new ArrayList<>();
        List<MyGuild.Invite> invites = new ArrayList<>();
        if (me.getRole().leads()) {
            Instant now = guilds.now();
            for (GuildJoinRequest r : guilds.requests.findByGuildIdAndExpiresAtAfterOrderById(guild.getId(), now)) {
                CardInfo card = guilds.cardOf(r.getAccountId());
                if (card != null) {
                    requests.add(new MyGuild.Request(r.getId(), card, r.getCreatedAt(), r.getExpiresAt()));
                }
            }
            for (GuildInvite i : guilds.invites.findByGuildIdAndExpiresAtAfterOrderById(guild.getId(), now)) {
                CardInfo card = guilds.cardOf(i.getAccountId());
                if (card != null) {
                    invites.add(new MyGuild.Invite(i.getId(), card, i.getInvitedBy(), i.getCreatedAt(), i.getExpiresAt()));
                }
            }
        }
        GuildRatings.Standing war = ratings.standing(guild.getId(), ratings.season(guilds.now()));
        return new MyGuild(guilds.card(guild), guild.getStatus(), guild.getExp(), guilds.levels.expToNext(guild.getLevel()),
                me.getRole(), war, members, requests, invites);
    }
}

package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.common.data.NightlyCheck;
import io.tanio.game.ticket.JoinTicket;
import io.tanio.game.ticket.TicketCodec;
import io.tanio.lobby.guild.application.GuildCreation;
import io.tanio.lobby.guild.application.GuildDirectory;
import io.tanio.lobby.guild.application.GuildNews;
import io.tanio.test.Answer;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/**
 * Guilds over REST (guild.md §1, §7, D154): creating with the fee, joining, requests and invites, roles, leave and kick with the
 * 24 h wait, transfer, the claim, disband, guild exp from results, the ticket, a deleted account, and the admin endpoints.
 */
@RecordApplicationEvents
class GuildApiTest extends ApiTest {

    private static final AtomicInteger NEXT_TAG = new AtomicInteger(100);

    @Autowired
    GuildCreation creation;
    @Autowired
    GuildDirectory directory;
    @Autowired
    List<NightlyCheck> checks;
    @Autowired
    DataSource dataSource;
    @Autowired
    ApplicationEvents appEvents;

    // ---------------------------------------------------------------- creating

    @Test
    void aNewGuildTakesTheFeeOnceAndItsCreatorLeadsIt() throws Exception {
        long leader = player(12);
        String tag = tag();
        Answer created = create(leader, "Iron Wolves " + tag, tag, "OPEN");

        assertThat(created.getStatus()).as(created.getBody().toString()).isEqualTo(200);
        assertThat(created.text("status")).isEqualTo("ACTIVE");
        assertThat(created.text("myRole")).isEqualTo("LEADER");
        assertThat(created.at("guild.members").asInt()).isEqualTo(1);
        assertThat(created.at("guild.memberCap").asInt()).isEqualTo(20);
        assertThat(created.text("guild.joinPolicy")).isEqualTo("OPEN");
        assertThat(created.at("expToNext").asLong()).isEqualTo(1000);
        long guildId = created.at("guild.guildId").asLong();
        assertThat(fees.calls).containsExactly(new FakeGuildFees.Call(leader, guildId, 500, "Iron Wolves " + tag, tag));
        assertThat(directory.of(leader).getTag()).as("in memory at once").isEqualTo(tag);

        assertThat(get(leader, "/social/guild").at("members.0.role").asText()).isEqualTo("LEADER");
        assertThat(get(player(1), "/social/guilds?query=" + tag.toLowerCase()).at("0.guildId").asLong()).as("by tag, any case")
                .isEqualTo(guildId);
        assertThat(get(player(1), "/social/guilds/{id}", guildId).text("name")).isEqualTo("Iron Wolves " + tag);

        assertThat(create(leader, "Another " + tag(), tag(), "OPEN").errorCode()).isEqualTo("GUILD_ALREADY_MEMBER");
        assertThat(create(player(10), "IRON WOLVES " + tag, tag(), "OPEN").errorCode()).as("names ignore case").isEqualTo("GUILD_NAME_TAKEN");
        assertThat(create(player(10), "Other " + tag(), tag, "OPEN").errorCode()).isEqualTo("GUILD_TAG_TAKEN");
        assertThat(create(player(9), "Young " + tag(), tag(), "OPEN").errorCode()).isEqualTo("GUILD_LEVEL_TOO_LOW");
        for (String[] bad : new String[][] {{"ab", "AB"}, {"Two  Spaces", "TS"}, {" Lead", "LS"}, {"Name#1", "NN"}, {"Good", "A"},
                {"Good", "ABCDE"}, {"12345", "NUM"}, {"Good", "12"}}) {
            assertThat(create(player(10), bad[0], bad[1], "OPEN").errorCode()).as(bad[0] + " " + bad[1]).isEqualTo("GUILD_NAME_INVALID");
        }
        assertThat(fees.calls).as("no fee for a refused name").hasSize(1);
    }

    @Test
    void aRefusedFeeFreesNameAndTag() throws Exception {
        long leader = player(10);
        String tag = tag();
        fees.refuse(HttpStatus.CONFLICT, "SHOP_INSUFFICIENT_FUNDS");
        Answer refused = create(leader, "Poor " + tag, tag, "REQUEST");
        assertThat(refused.getStatus()).isEqualTo(409);
        assertThat(refused.errorCode()).isEqualTo("SHOP_INSUFFICIENT_FUNDS");
        assertThat(count("guild WHERE tag = ?", tag)).isZero();
        assertThat(count("guild_member WHERE account_id = ?", leader)).isZero();

        fees.reset();
        assertThat(create(leader, "Poor " + tag, tag, "REQUEST").text("status")).isEqualTo("ACTIVE");
    }

    @Test
    void withoutAnAnswerTheGuildWaitsAndTheJobOrARepeatFinishesIt() throws Exception {
        long leader = player(10);
        String tag = tag();
        fees.silent();
        Answer waiting = create(leader, "Patient " + tag, tag, "OPEN");
        assertThat(waiting.getStatus()).isEqualTo(200);
        assertThat(waiting.text("status")).isEqualTo("CREATING");
        long guildId = waiting.at("guild.guildId").asLong();
        assertThat(post(player(5), "/social/guilds/{id}/join-requests", null, guildId).errorCode()).isEqualTo("GUILD_NOT_FOUND");
        assertThat(get(player(5), "/social/guilds?query=" + tag).getBody()).as("not in the search").isEmpty();
        assertThat(post(leader, "/social/guild/leave", null).errorCode()).isEqualTo("GUILD_CREATING");
        assertThat(directory.of(leader)).isNull();

        fees.reset();
        assertThat(creation.finishOpen()).as("not before 2 minutes").isEqualTo("0 of 0 guilds settled");
        clock.goForward(Duration.ofMinutes(3));
        assertThat(creation.finishOpen()).isEqualTo("1 of 1 guilds settled");
        assertThat(get(leader, "/social/guild").text("status")).isEqualTo("ACTIVE");
        assertThat(fees.calls).extracting(FakeGuildFees.Call::getGuildId).as("asked again for the same guild").containsExactly(guildId);

        long other = player(10);
        String otherTag = tag();
        fees.silent();
        long second = create(other, "Patient " + otherTag, otherTag, "OPEN").at("guild.guildId").asLong();
        fees.reset();
        Answer again = create(other, "Changed Mind", tag(), "CLOSED");
        assertThat(again.at("guild.guildId").asLong()).as("a repeated create goes on with the waiting guild").isEqualTo(second);
        assertThat(again.text("status")).isEqualTo("ACTIVE");
        assertThat(again.text("guild.name")).isEqualTo("Patient " + otherTag);
    }

    // ---------------------------------------------------------------- joining

    @Test
    void joinPoliciesRequestsAndTheLowestLevel() throws Exception {
        long leader = player(10);
        long guildId = guild(leader, "REQUEST");
        long asker = player(3);

        Answer asked = post(asker, "/social/guilds/{id}/join-requests", null, guildId);
        assertThat(asked.at("joined").asBoolean()).isFalse();
        long requestId = asked.at("requestId").asLong();
        assertThat(post(asker, "/social/guilds/{id}/join-requests", null, guildId).at("requestId").asLong()).as("asked twice")
                .isEqualTo(requestId);
        assertThat(get(asker, "/social/guild-invites").at("requests.0.guild.guildId").asLong()).isEqualTo(guildId);
        assertThat(get(leader, "/social/guild").at("requests.0.card.accountId").asLong()).isEqualTo(asker);
        assertThat(get(asker, "/social/guild").errorCode()).isEqualTo("GUILD_NONE");

        long other = guild(player(10), "OPEN");
        assertThat(post(asker, "/social/guilds/{id}/join-requests", null, other).at("joined").asBoolean()).as("OPEN: at once").isTrue();
        assertThat(count("guild_join_request WHERE account_id = ?", asker)).as("a member's requests are gone").isZero();
        assertThat(post(leader, "/social/guild/join-requests/{id}/accept", null, requestId).errorCode()).isEqualTo("GUILD_REQUEST_NOT_FOUND");

        assertThat(patch(leader, "/social/guild", "{'joinPolicy': 'CLOSED'}").text("joinPolicy")).isEqualTo("CLOSED");
        assertThat(post(player(3), "/social/guilds/{id}/join-requests", null, guildId).errorCode()).isEqualTo("GUILD_CLOSED");
        patch(leader, "/social/guild", "{'joinPolicy': 'REQUEST', 'minLevelToJoin': 5}");
        assertThat(post(player(4), "/social/guilds/{id}/join-requests", null, guildId).errorCode()).isEqualTo("GUILD_LEVEL_TOO_LOW");

        long newcomer = player(5);
        long requested = post(newcomer, "/social/guilds/{id}/join-requests", null, guildId).at("requestId").asLong();
        assertThat(post(leader, "/social/guild/join-requests/{id}/accept", null, requested).getStatus()).isEqualTo(204);
        assertThat(get(newcomer, "/social/guild").text("myRole")).isEqualTo("MEMBER");
        long rejected = player(5);
        long rejectedRequest = post(rejected, "/social/guilds/{id}/join-requests", null, guildId).at("requestId").asLong();
        assertThat(post(newcomer, "/social/guild/join-requests/{id}/reject", null, rejectedRequest).errorCode()).isEqualTo("GUILD_NOT_ALLOWED");
        assertThat(post(leader, "/social/guild/join-requests/{id}/reject", null, rejectedRequest).getStatus()).isEqualTo(204);
        assertThat(get(rejected, "/social/guild-invites").at("requests").size()).isZero();

        long busy = player(5);
        for (int i = 0; i < 5; i++) {
            post(busy, "/social/guilds/{id}/join-requests", null, guild(player(10), "REQUEST"));
        }
        assertThat(post(busy, "/social/guilds/{id}/join-requests", null, guildId).errorCode()).isEqualTo("GUILD_REQUEST_LIMIT");
        clock.goForward(Duration.ofDays(7));
        assertThat(post(busy, "/social/guilds/{id}/join-requests", null, guildId).at("joined").asBoolean())
                .as("requests end after 7 days").isFalse();
    }

    @Test
    void invitesBringPlayersInAndABlockMakesThemNothing() throws Exception {
        long leader = player(10);
        long guildId = guild(leader, "CLOSED");
        long invited = player(1);
        assertThat(post(leader, "/social/guild/invites", "{'accountId': " + invited + "}").getStatus()).isEqualTo(204);
        Answer mine = get(invited, "/social/guild-invites");
        assertThat(mine.at("invites.0.guild.guildId").asLong()).isEqualTo(guildId);
        assertThat(mine.at("invites.0.invitedBy.accountId").asLong()).isEqualTo(leader);
        long inviteId = mine.at("invites.0.inviteId").asLong();
        assertThat(post(invited, "/social/guild-invites/{id}/accept", null, inviteId).at("guildId").asLong()).as("CLOSED and level 1")
                .isEqualTo(guildId);
        assertThat(post(invited, "/social/guild/invites", "{'accountId': " + player(1) + "}").errorCode()).isEqualTo("GUILD_NOT_ALLOWED");
        assertThat(post(leader, "/social/guild/invites", "{'accountId': " + invited + "}").errorCode()).isEqualTo("GUILD_PLAYER_IN_GUILD");

        long blocker = player(1);
        put(blocker, "/social/blocks/" + leader, null);
        assertThat(post(leader, "/social/guild/invites", "{'accountId': " + blocker + "}").getStatus()).as("the same answer").isEqualTo(204);
        assertThat(count("guild_invite WHERE account_id = ?", blocker)).isZero();

        long decliner = player(1);
        post(leader, "/social/guild/invites", "{'accountId': " + decliner + "}");
        long declined = get(decliner, "/social/guild-invites").at("invites.0.inviteId").asLong();
        assertThat(post(decliner, "/social/guild-invites/{id}/decline", null, declined).getStatus()).isEqualTo(204);
        assertThat(post(decliner, "/social/guild-invites/{id}/accept", null, declined).errorCode()).isEqualTo("GUILD_INVITE_NOT_FOUND");

        long asker = player(1);
        post(leader, "/social/guild/invites", "{'accountId': " + asker + "}");
        assertThat(post(asker, "/social/guilds/{id}/join-requests", null, guildId).at("joined").asBoolean())
                .as("a request with an open invite joins, also when CLOSED").isTrue();
    }

    @Test
    void theMemberCapComesFromTheLevel() throws Exception {
        long leader = player(10);
        long guildId = guild(leader, "OPEN");
        db.update("UPDATE guild SET member_count = 20 WHERE id = ?", guildId);
        assertThat(post(player(1), "/social/guilds/{id}/join-requests", null, guildId).errorCode()).isEqualTo("GUILD_FULL");
        db.update("UPDATE guild SET level = 2 WHERE id = ?", guildId);
        assertThat(post(player(1), "/social/guilds/{id}/join-requests", null, guildId).at("joined").asBoolean()).as("22 at level 2")
                .isTrue();
    }

    // ---------------------------------------------------------------- roles, leave, kick, transfer, claim, disband

    @Test
    void rolesKicksAndTheWaitOf24Hours() throws Exception {
        long leader = player(10);
        long guildId = guild(leader, "OPEN");
        long vice1 = joined(guildId);
        long vice2 = joined(guildId);
        long member = joined(guildId);
        long other = joined(guildId);
        assertThat(role(leader, vice1, "VICE").getStatus()).isEqualTo(204);
        role(leader, vice2, "VICE");
        assertThat(role(leader, member, "VICE").errorCode()).isEqualTo("GUILD_VICE_LIMIT");
        assertThat(role(vice1, member, "VICE").errorCode()).isEqualTo("GUILD_NOT_ALLOWED");
        assertThat(role(leader, member, "LEADER").errorCode()).isEqualTo("VALIDATION_FAILED");

        assertThat(post(vice1, "/social/guild/members/{id}/kick", null, vice2).errorCode()).isEqualTo("GUILD_NOT_ALLOWED");
        assertThat(post(vice1, "/social/guild/members/{id}/kick", null, leader).errorCode()).isEqualTo("GUILD_NOT_ALLOWED");
        assertThat(post(member, "/social/guild/members/{id}/kick", null, other).errorCode()).isEqualTo("GUILD_NOT_ALLOWED");
        assertThat(post(vice1, "/social/guild/members/{id}/kick", null, member).getStatus()).isEqualTo(204);
        assertThat(directory.of(member)).as("out of memory at once").isNull();
        long elsewhere = guild(player(10), "OPEN");
        assertThat(post(member, "/social/guilds/{id}/join-requests", null, elsewhere).errorCode()).isEqualTo("GUILD_COOLDOWN");
        db.update("UPDATE player_card SET level = 10 WHERE account_id = ?", member);
        assertThat(create(member, "Revenge " + tag(), tag(), "OPEN").errorCode()).isEqualTo("GUILD_COOLDOWN");

        assertThat(post(leader, "/social/guild/leave", null).errorCode()).isEqualTo("GUILD_LEADER_MUST_TRANSFER");
        assertThat(post(other, "/social/guild/leave", null).getStatus()).isEqualTo(204);
        assertThat(get(leader, "/social/guild").at("guild.members").asInt()).isEqualTo(3);

        clock.goForward(Duration.ofHours(24));
        assertThat(post(member, "/social/guilds/{id}/join-requests", null, elsewhere).at("joined").asBoolean()).isTrue();
        assertThat(post(other, "/social/guilds/{id}/join-requests", null, guildId).at("joined").asBoolean()).isTrue();
    }

    @Test
    void transferClaimAndDisband() throws Exception {
        long leader = player(10);
        String tag = tag();
        long guildId = create(leader, "Old Guard " + tag, tag, "OPEN").at("guild.guildId").asLong();
        long heir = joined(guildId);
        long vice = joined(guildId);
        long member = joined(guildId);
        role(leader, vice, "VICE");

        assertThat(post(leader, "/social/guild/transfer", "{'accountId': " + heir + "}").getStatus()).isEqualTo(204);
        assertThat(get(heir, "/social/guild").text("myRole")).isEqualTo("LEADER");
        assertThat(get(leader, "/social/guild").text("myRole")).as("a free vice place").isEqualTo("VICE");
        assertThat(get(heir, "/social/guilds/{id}", guildId).at("leader.accountId").asLong()).isEqualTo(heir);

        assertThat(post(vice, "/social/guild/claim", null).errorCode()).isEqualTo("GUILD_LEADER_ACTIVE");
        db.update("UPDATE player_card SET last_seen_at = ? WHERE account_id = ?", java.sql.Timestamp.from(clock.instant()), heir);
        clock.goForward(Duration.ofDays(15));
        assertThat(post(member, "/social/guild/claim", null).errorCode()).as("vices first").isEqualTo("GUILD_NOT_ALLOWED");
        assertThat(post(vice, "/social/guild/claim", null).getStatus()).isEqualTo(204);
        assertThat(get(vice, "/social/guild").text("myRole")).isEqualTo("LEADER");
        assertThat(get(heir, "/social/guild").text("myRole")).isEqualTo("MEMBER");

        assertThat(delete(vice, "/social/guild").errorCode()).isEqualTo("GUILD_NOT_EMPTY");
        for (long kicked : new long[] {leader, heir, member}) {
            post(vice, "/social/guild/members/{id}/kick", null, kicked);
        }
        assertThat(delete(vice, "/social/guild").getStatus()).isEqualTo(204);
        db.update("UPDATE player_card SET level = 10 WHERE account_id = ?", vice);
        assertThat(db.queryForObject("SELECT CONCAT(status, ' ', name, ' ', IFNULL(tag, '-')) FROM guild WHERE id = ?", String.class, guildId))
                .isEqualTo("DISBANDED ~" + guildId + " -");
        assertThat(create(vice, "Old Guard " + tag, tag, "OPEN").text("status")).as("no wait after disbanding; name and tag free")
                .isEqualTo("ACTIVE");

        long alone = player(10);
        guild(alone, "OPEN");
        assertThat(post(alone, "/social/guild/leave", null).getStatus()).as("a leader alone disbands by leaving").isEqualTo(204);
        assertThat(get(alone, "/social/guild").errorCode()).isEqualTo("GUILD_NONE");
    }

    // ---------------------------------------------------------------- guild exp, ticket, deleted accounts

    @Test
    void killsInTeamModesGiveGuildExpOnceWhileThePlayerIsAMember() throws Exception {
        long leader = player(10);
        long guildId = guild(leader, "OPEN");
        long member = joined(guildId);

        String life = result(member, "TEAMS2", 3, guildId);
        assertDone(events(life));
        assertDone(events(life));
        assertDone(events(result(member, "FFA", 5, guildId), result(member, "TEAMS2", 0, guildId), result(leader, "TEAMS2", 4, guildId + 1)));
        assertThat(exp(guildId)).as("3 kills once; FFA, no kills, another guild: nothing").isEqualTo("1 3");

        db.update("UPDATE guild SET exp = 998 WHERE id = ?", guildId);
        assertDone(events(result(leader, "TEAMS2", 5, guildId)));
        assertThat(exp(guildId)).isEqualTo("2 3");
        assertThat(get(leader, "/social/guild").at("guild.memberCap").asInt()).isEqualTo(22);

        post(leader, "/social/guild/members/{id}/kick", null, member);
        assertDone(events(result(member, "TEAMS2", 7, guildId)));
        assertThat(exp(guildId)).as("not a member any more").isEqualTo("2 3");
    }

    @Test
    void aQualifiedWinOfAMemberGivesTheGuildExpPerWin() throws Exception {
        long leader = player(10);
        long guildId = guild(leader, "OPEN");
        assertDone(events(finalLife(leader, 2, true, true, guildId), finalLife(leader, 0, true, false, guildId),
                finalLife(leader, 0, false, true, guildId), finalLife(leader, 0, true, null, guildId)));
        assertThat(exp(guildId)).as("2 kills + 10 for the qualified win").isEqualTo("1 12");
    }

    @Test
    void theTicketCarriesTheGuild() throws Exception {
        long leader = player(10);
        String tag = tag();
        long guildId = guild(leader, "OPEN", tag);
        TicketCodec codec = new TicketCodec(TICKET_SECRET);
        JoinTicket ticket = codec.read(play(leader).text("ticket"), clock.instant());
        assertThat(ticket.getGuildId()).isEqualTo(guildId);
        assertThat(ticket.getGuildTag()).isEqualTo(tag);
        assertThat(ticket.getGuildRole()).as("battle commands (step 4f)").isEqualTo("LEADER");
        assertThat(ticket.isGuildCommander()).isTrue();
        long member = joined(guildId);
        assertThat(codec.read(play(member).text("ticket"), clock.instant()).getGuildRole()).isEqualTo("MEMBER");

        long loner = player(1);
        JoinTicket without = codec.read(play(loner).text("ticket"), clock.instant());
        assertThat(without.getGuildId()).isNull();
        assertThat(without.getGuildTag()).isNull();
        assertThat(without.getGuildRole()).isNull();
    }

    @Test
    void aDeletedLeaderPassesTheLeadAndTheLastMemberEndsTheGuild() throws Exception {
        long leader = player(10);
        long guildId = guild(leader, "OPEN");
        long first = joined(guildId);
        long vice = joined(guildId);
        role(leader, vice, "VICE");
        assertDone(events(status(leader, "DELETED")));
        assertThat(get(vice, "/social/guild").text("myRole")).as("a vice before the longest-serving member").isEqualTo("LEADER");
        assertThat(get(first, "/social/guild").at("guild.members").asInt()).isEqualTo(2);

        assertDone(events(status(vice, "DELETED")));
        assertThat(get(first, "/social/guild").text("myRole")).isEqualTo("LEADER");
        assertDone(events(status(first, "DELETED")));
        assertThat(db.queryForObject("SELECT status FROM guild WHERE id = ?", String.class, guildId)).isEqualTo("DISBANDED");
    }

    // ---------------------------------------------------------------- admin

    @Test
    void adminsFindRenameChangeTheLeaderAndDisband() throws Exception {
        long leader = player(10);
        String tag = tag();
        long guildId = create(leader, "Bad Name " + tag, tag, "OPEN").at("guild.guildId").asLong();
        long member = joined(guildId);
        String takenTag = tag();
        guild(player(10), "OPEN", takenTag);

        assertThat(get(ADMIN, "/admin/lobby/guilds?query=" + guildId).at("0.name").asText()).isEqualTo("Bad Name " + tag);
        Answer details = get(ADMIN, "/admin/lobby/guilds/{id}", guildId);
        assertThat(details.at("members").size()).isEqualTo(2);
        assertThat(details.text("status")).isEqualTo("ACTIVE");

        assertThat(post(ADMIN, "/admin/lobby/guilds/{id}/rename", "{'tag': '" + takenTag + "', 'reason': 'ticket 7'}", guildId).errorCode())
                .isEqualTo("GUILD_TAG_TAKEN");
        String newTag = tag();
        Answer renamed = post(ADMIN, "/admin/lobby/guilds/{id}/rename", "{'name': 'Clean Name " + newTag + "', 'tag': '" + newTag
                + "', 'reason': 'ticket 7'}", guildId);
        assertThat(renamed.text("name")).isEqualTo("Clean Name " + newTag);
        assertThat(directory.of(member).getTag()).as("the new tag in memory").isEqualTo(newTag);

        assertThat(post(ADMIN, "/admin/lobby/guilds/{id}/leader", "{'accountId': " + member + ", 'reason': 'ticket 8'}", guildId)
                .at("leaderId").asLong()).isEqualTo(member);
        assertThat(post(ADMIN, "/admin/lobby/guilds/{id}/disband", "{'reason': 'ticket 9'}", guildId).text("status")).isEqualTo("DISBANDED");
        assertThat(directory.of(member)).isNull();
        assertThat(post(member, "/social/guilds/{id}/join-requests", null, guild(player(10), "OPEN")).at("joined").asBoolean())
                .as("no wait after an admin's disband").isTrue();
        assertThat(count("admin_audit WHERE target_type = 'GUILD' AND target_id = ?", String.valueOf(guildId))).isEqualTo(3);
        assertThat(post(player(1), "/admin/lobby/guilds/{id}/disband", "{'reason': 'ticket 9'}", guildId).getStatus()).isEqualTo(403);
    }

    @Test
    void theGuildAndItsMembersGoToTheProfileCardsAndTheBoards() throws Exception {
        long leader = player(10);
        String tag = tag();
        long guildId = guild(leader, "OPEN", tag);
        assertThat(guildCards(guildId)).as("shown from the fee on").containsExactly("player 1 1 " + tag, "ranking 1 1 " + tag);
        assertThat(memberships(leader)).containsExactly("1 " + guildId);
        long member = joined(guildId);
        long kicked = joined(guildId);
        long left = joined(guildId);
        post(leader, "/social/guild/members/{id}/kick", null, kicked);
        post(left, "/social/guild/leave", null);
        assertThat(memberships(member)).containsExactly("1 " + guildId);
        assertThat(memberships(kicked)).containsExactly("1 " + guildId, "2 null");
        assertThat(memberships(left)).containsExactly("1 " + guildId, "2 null");

        db.update("UPDATE guild SET exp = 998 WHERE id = ?", guildId);
        assertDone(events(result(leader, "TEAMS2", 5, guildId)));
        String newTag = tag();
        post(ADMIN, "/admin/lobby/guilds/{id}/rename", "{'tag': '" + newTag + "', 'reason': 'ticket 7'}", guildId);
        assertThat(guildCards(guildId)).as("a level up, a new tag").endsWith("player 2 2 " + tag, "ranking 2 2 " + tag,
                "player 3 2 " + newTag, "ranking 3 2 " + newTag);

        db.update("UPDATE player_card SET guild_version = 5 WHERE account_id = ?", member);
        Answer sent = post(ADMIN, "/admin/lobby/guilds/send-cards", "{'reason': 'after the deploy of step 4f'}");
        assertThat(sent.at("guilds").asInt()).isPositive();
        assertThat(sent.at("members").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(sent.at("leavers").asLong()).isZero();
        assertThat(memberships(member)).as("the same versions again").containsExactly("1 " + guildId, "5 " + guildId);
        assertThat(memberships(leader)).containsExactly("1 " + guildId, "1 " + guildId);
        assertThat(guildCards(guildId)).endsWith("player 3 2 " + newTag, "ranking 3 2 " + newTag, "player 3 2 " + newTag,
                "ranking 3 2 " + newTag);
        assertThat(memberships(kicked)).as("not a member").hasSize(2);
        assertThat(count("admin_audit WHERE action = 'GUILD_CARDS'")).isPositive();
        assertThat(post(leader, "/admin/lobby/guilds/send-cards", "{'reason': 'x'}").getStatus()).isEqualTo(403);
        Answer all = post(ADMIN, "/admin/lobby/guilds/send-cards", "{'reason': 'a rollback of the lobby', 'leavers': true}");
        assertThat(all.at("leavers").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(memberships(kicked)).as("in no guild: sent again with its version").containsExactly("1 " + guildId, "2 null",
                "2 null");
        assertThat(memberships(member)).as("a member: only with its guild").containsExactly("1 " + guildId, "5 " + guildId,
                "5 " + guildId);

        post(ADMIN, "/admin/lobby/guilds/{id}/disband", "{'reason': 'ticket 9'}", guildId);
        assertThat(memberships(member)).endsWith("6 null");
        assertThat(memberships(leader)).endsWith("2 null");
        assertThat(guildCards(guildId)).endsWith("player 4 2 null", "ranking 4 2 null");
        post(ADMIN, "/admin/lobby/guilds/send-cards", "{'reason': 'again'}");
        assertThat(guildCards(guildId)).as("a disbanded guild is sent again too").endsWith("player 4 2 null", "ranking 4 2 null",
                "player 4 2 null", "ranking 4 2 null");
        assertThat(memberships(member)).as("players in no guild only with leavers").endsWith("5 " + guildId, "6 null");
        assertThat(db.queryForList("SELECT DISTINCT destination FROM outbox WHERE type = 'GuildMembershipChanged'", String.class))
                .as("ranking gets the guild with ProfileChanged of player-service").containsExactly("player");
    }

    /** GuildChanged in the outbox, oldest first: "destination version level tag". */
    private List<String> guildCards(long guildId) {
        return db.queryForList("SELECT CONCAT(destination, ' ', JSON_EXTRACT(payload, '$.version'), ' ', JSON_EXTRACT(payload, '$.level'),"
                + " ' ', JSON_UNQUOTE(JSON_EXTRACT(payload, '$.tag'))) FROM outbox WHERE type = 'GuildChanged' AND aggregate_id = ?"
                + " ORDER BY id", String.class, guildId);
    }

    /** GuildMembershipChanged in the outbox, oldest first: "version guildId". */
    private List<String> memberships(long accountId) {
        return db.queryForList("SELECT CONCAT(JSON_EXTRACT(payload, '$.version'), ' ', JSON_EXTRACT(payload, '$.guildId')) FROM outbox"
                + " WHERE type = 'GuildMembershipChanged' AND aggregate_id = ? ORDER BY id", String.class, accountId);
    }

    @Test
    void theNightlyCheckFindsWrongNumbersAndAGuildThatWaitsForItsFee() throws Exception {
        long leader = player(10);
        long guildId = guild(leader, "OPEN");
        long member = joined(guildId);
        assertThat(guildProblems(guildId)).isEmpty();

        db.update("UPDATE guild SET member_count = 3 WHERE id = ?", guildId);
        assertThat(guildProblems(guildId)).containsExactly("guild " + guildId + " (ACTIVE): member_count 3, 2 member rows, 1 leaders,"
                + " 1 of them the leader_id: GET /admin/lobby/guilds/" + guildId);
        db.update("UPDATE guild SET member_count = 2, leader_id = ? WHERE id = ?", member, guildId);
        assertThat(guildProblems(guildId)).singleElement().asString().contains("1 leaders, 0 of them the leader_id");
        db.update("UPDATE guild SET leader_id = ? WHERE id = ?", leader, guildId);
        assertThat(post(ADMIN, "/admin/lobby/guilds/{id}/disband", "{'reason': 'test'}", guildId).getStatus()).isEqualTo(200);
        db.update("INSERT INTO guild_member (account_id, guild_id, role, joined_at) VALUES (?, ?, 'MEMBER', NOW(3))", player(), guildId);
        assertThat(guildProblems(guildId)).singleElement().asString().startsWith("guild " + guildId + " (DISBANDED): member_count 0, 1 member rows");
        db.update("DELETE FROM guild_member WHERE guild_id = ?", guildId);

        long patient = player(10);
        fees.silent();
        long waiting = create(patient, "Waiting " + tag(), tag(), "OPEN").at("guild.guildId").asLong();
        assertThat(guildProblems(waiting)).as("not within the first hour").isEmpty();
        db.update("UPDATE guild SET created_at = created_at - INTERVAL 61 MINUTE WHERE id = ?", waiting);
        assertThat(guildProblems(waiting)).singleElement().asString().contains("waits for its fee since")
                .endsWith("POST /internal/players/" + patient + "/guild-fee?");
        fees.reset();
        creation.finishOpen(); // so the other tests find no old guild that waits
        assertThat(guildProblems(waiting)).isEmpty();
    }

    // ---------------------------------------------------------------- races and repeats (the review of D156)

    @Test
    void aTransferCommittedWhileALeaveWaitsForTheGuildIsSeen() throws Exception {
        long leader = player(10);
        long guildId = guild(leader, "OPEN");
        long member = joined(guildId);
        try (Connection other = dataSource.getConnection()) {
            other.setAutoCommit(false);
            sql(other, "SELECT id FROM guild WHERE id = ? FOR UPDATE", guildId);
            CompletableFuture<Answer> leave = CompletableFuture.supplyAsync(() -> call(() -> post(member, "/social/guild/leave", null)));
            Thread.sleep(500); // the leave waits for the guild's lock now
            sql(other, "UPDATE guild_member SET role = 'LEADER' WHERE account_id = ?", member);
            sql(other, "UPDATE guild_member SET role = 'VICE' WHERE account_id = ?", leader);
            sql(other, "UPDATE guild SET leader_id = ? WHERE id = ?", member, guildId);
            other.commit();
            assertThat(leave.get(10, TimeUnit.SECONDS).errorCode()).as("the new leader can't just go").isEqualTo("GUILD_LEADER_MUST_TRANSFER");
        }
        assertThat(count("guild_member WHERE guild_id = ? AND role = 'LEADER'", guildId)).isEqualTo(1);
    }

    @Test
    void theJobDoesntAskForAFeeThatACreateIsAskingForNow() throws Exception {
        long leader = player(10);
        String tag = tag();
        fees.release = new CountDownLatch(1);
        CompletableFuture<Answer> create = CompletableFuture.supplyAsync(() -> call(() -> create(leader, "One Call " + tag, tag, "OPEN")));
        assertThat(fees.started.tryAcquire(10, TimeUnit.SECONDS)).isTrue();
        long guildId = db.queryForObject("SELECT id FROM guild WHERE tag = ?", Long.class, tag);
        clock.goForward(Duration.ofMinutes(3));
        creation.finishOpen();
        fees.release.countDown();
        assertThat(create.get(10, TimeUnit.SECONDS).text("status")).isEqualTo("ACTIVE");
        assertThat(fees.calls.stream().filter(c -> c.getGuildId() == guildId).count()).as("one call at a time").isEqualTo(1);
    }

    @Test
    void aRepeatWithinAnHourNotifiesNobodyAgainAndABlockedLeaderHearsNothing() throws Exception {
        long leader = player(10);
        long guildId = guild(leader, "REQUEST");
        long vice = joinedByInvite(leader);
        role(leader, vice, "VICE");
        long asker = player(1);
        put(vice, "/social/blocks/" + asker, null);

        long requestId = post(asker, "/social/guilds/{id}/join-requests", null, guildId).at("requestId").asLong();
        assertThat(delete(asker, "/social/guild-join-requests/{id}", requestId).getStatus()).isEqualTo(204);
        assertThat(post(asker, "/social/guilds/{id}/join-requests", null, guildId).at("requestId").asLong()).as("the same row")
                .isEqualTo(requestId);
        assertThat(notices("GUILD_REQUEST", leader)).as("once within an hour").isEqualTo(1);
        assertThat(notices("GUILD_REQUEST", vice)).as("a block either way").isZero();
        clock.goForward(Duration.ofMinutes(61));
        assertThat(post(leader, "/social/guild/join-requests/{id}/reject", null, requestId).getStatus()).isEqualTo(204);
        post(asker, "/social/guilds/{id}/join-requests", null, guildId);
        assertThat(notices("GUILD_REQUEST", leader)).isEqualTo(2);

        long invited = player(1);
        long inviteId = invite(leader, invited);
        assertThat(post(invited, "/social/guild-invites/{id}/decline", null, inviteId).getStatus()).isEqualTo(204);
        assertThat(invite(leader, invited)).isEqualTo(inviteId);
        assertThat(notices("GUILD_INVITE", invited)).isEqualTo(1);
        assertThat(delete(leader, "/social/guild/invites/{id}", inviteId).getStatus()).isEqualTo(204);
        assertThat(post(invited, "/social/guild-invites/{id}/accept", null, inviteId).errorCode()).isEqualTo("GUILD_INVITE_NOT_FOUND");
    }

    @Test
    void anAdminRemovesAGuildThatWaitsForItsFeeAndANullPolicyIsRequest() throws Exception {
        long leader = player(10);
        String tag = tag();
        fees.silent();
        Answer waiting = post(leader, "/social/guilds", "{'name': 'Stuck " + tag + "', 'tag': '" + tag + "', 'joinPolicy': null}");
        assertThat(waiting.text("status")).isEqualTo("CREATING");
        assertThat(waiting.text("guild.joinPolicy")).isEqualTo("REQUEST");
        long guildId = waiting.at("guild.guildId").asLong();
        assertThat(post(ADMIN, "/admin/lobby/guilds/{id}/disband", "{'reason': 'stuck'}", guildId).getStatus()).isEqualTo(200);
        assertThat(count("guild WHERE id = ?", guildId)).isZero();
        assertThat(count("guild_member WHERE account_id = ?", leader)).isZero();
        fees.reset();
        assertThat(create(leader, "Stuck " + tag, tag, "OPEN").text("status")).as("name and tag are free").isEqualTo("ACTIVE");

        String upper = tag();
        long renamed = guild(player(10), "OPEN", upper);
        Answer big = post(ADMIN, "/admin/lobby/guilds/{id}/rename", "{'name': 'GUILD " + upper + "', 'reason': 'case'}", renamed);
        assertThat(big.text("name")).as("only the case of its own name").isEqualTo("GUILD " + upper);
    }

    // ---------------------------------------------------------------- helpers

    private long notices(String kind, long to) {
        return appEvents.stream(GuildNews.Notify.class).filter(n -> n.getKind().equals(kind) && n.getTo().contains(to)).count();
    }

    private long invite(long by, long accountId) throws Exception {
        assertThat(post(by, "/social/guild/invites", "{'accountId': " + accountId + "}").getStatus()).isEqualTo(204);
        return get(accountId, "/social/guild-invites").at("invites.0.inviteId").asLong();
    }

    /** A new player who accepted an invite of this leader. */
    private long joinedByInvite(long leader) throws Exception {
        long account = player(1);
        long inviteId = invite(leader, account);
        assertThat(post(account, "/social/guild-invites/{id}/accept", null, inviteId).getStatus()).isEqualTo(200);
        return account;
    }

    private static void sql(Connection c, String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = c.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                statement.setObject(i + 1, values[i]);
            }
            statement.execute();
        }
    }

    private static <T> T call(Callable<T> work) {
        try {
            return work.call();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private List<String> guildProblems(long guildId) {
        NightlyCheck check = checks.stream().filter(c -> c.name().equals("guilds")).findFirst().orElseThrow(IllegalStateException::new);
        return check.problems().stream().filter(p -> p.startsWith("guild " + guildId + " ")).collect(Collectors.toList());
    }

    /** A player whose card has arrived, at this level. */
    private long player(int level) throws Exception {
        long account = player();
        db.update("UPDATE player_card SET level = ? WHERE account_id = ?", level, account);
        return account;
    }

    private static String tag() {
        return "T" + NEXT_TAG.incrementAndGet();
    }

    private Answer create(long leader, String name, String tag, String policy) throws Exception {
        return post(leader, "/social/guilds", "{'name': '" + name + "', 'tag': '" + tag + "', 'joinPolicy': '" + policy + "'}");
    }

    private long guild(long leader, String policy) throws Exception {
        return guild(leader, policy, tag());
    }

    private long guild(long leader, String policy, String tag) throws Exception {
        Answer created = create(leader, "Guild " + tag, tag, policy);
        assertThat(created.getStatus()).as(created.getBody().toString()).isEqualTo(200);
        return created.at("guild.guildId").asLong();
    }

    /** A new player who joined this OPEN guild. */
    private long joined(long guildId) throws Exception {
        long account = player(1);
        Answer answer = post(account, "/social/guilds/{id}/join-requests", null, guildId);
        assertThat(answer.at("joined").asBoolean()).as(answer.getBody().toString()).isTrue();
        return account;
    }

    private Answer role(long me, long account, String role) throws Exception {
        return post(me, "/social/guild/members/{id}/role", "{'role': '" + role + "'}", account);
    }

    /** ResultRecorded of ranking with a guild. */
    private static String result(long account, String mode, int kills, long guildId) {
        return "{'eventId': '" + UUID.randomUUID() + "', 'type': 'ResultRecorded', 'aggregateId': " + account
                + ", 'occurredAt': '2026-12-22T12:00:00Z', 'payload': {'mode': '" + mode + "', 'endedAt': '2026-12-22T12:00:00Z',"
                + " 'score': 900, 'earned': 800, 'activeSeconds': 120, 'kills': " + kills + ", 'botKills': 4, 'shapes': 9, 'gems': 1,"
                + " 'maxLevel': 20, 'endReason': 'KILLED', 'guildId': " + guildId + "}}";
    }

    /** The final life of a Domination match (D171): qualified, won (null = a draw). */
    private static String finalLife(long account, int kills, boolean qualified, Boolean won, long guildId) {
        return "{'eventId': '" + UUID.randomUUID() + "', 'type': 'ResultRecorded', 'aggregateId': " + account
                + ", 'occurredAt': '2026-12-22T12:00:00Z', 'payload': {'mode': 'DOMINATION', 'endedAt': '2026-12-22T12:00:00Z',"
                + " 'score': 900, 'earned': 800, 'activeSeconds': 120, 'kills': " + kills + ", 'botKills': 0, 'shapes': 9, 'gems': 1,"
                + " 'maxLevel': 20, 'endReason': 'MATCH_END', 'guildId': " + guildId + ", 'qualified': " + qualified + ", 'won': " + won
                + "}}";
    }

    /** "level exp" of the guild. */
    private String exp(long guildId) {
        return db.queryForObject("SELECT CONCAT(level, ' ', exp) FROM guild WHERE id = ?", String.class, guildId);
    }
}

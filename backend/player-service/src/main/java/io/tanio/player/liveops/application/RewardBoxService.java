package io.tanio.player.liveops.application;

import io.tanio.common.data.Json;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.common.gamedata.Reward;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.player.liveops.domain.BoxSource;
import io.tanio.player.liveops.domain.RewardBox;
import io.tanio.player.liveops.domain.RewardBoxRepository;
import io.tanio.player.liveops.domain.RewardCampaign;
import io.tanio.player.liveops.domain.RewardCampaignRepository;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.application.ProgressionService;
import io.tanio.player.shop.application.Received;
import io.tanio.player.shop.application.RewardService;
import io.tanio.player.wallet.application.WalletService;
import io.tanio.player.wallet.domain.WalletReason;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Reward boxes (liveops.md §3, D159): made when the player looks, claimed one by one. */
@Slf4j
@Service
@RequiredArgsConstructor
public class RewardBoxService {

    /** More open boxes than this are never there: a box of each running campaign, the daily one, the birthday, some from admins. */
    static final int OPEN_LIMIT = 50;

    private final RewardBoxRepository boxes;
    private final RewardCampaignRepository campaigns;
    private final BoxMaker maker;
    private final ProfileService profiles;
    private final RewardService rewards;
    private final WalletService wallets;
    private final ProgressionService progression;
    private final Transactions transactions;
    private final Json json;
    private final Clock clock;

    /** Makes the boxes that are due now, then lists the open ones, newest first, and the login calendar. */
    public RewardsInfo open(Long accountId) {
        return transactions.run(() -> {
            Player player = profiles.lockActive(accountId);
            Instant now = clock.instant();
            maker.makeDue(player, now);
            List<RewardBox> open = boxes.open(accountId, now, PageRequest.of(0, OPEN_LIMIT));
            Map<Long, RewardCampaign> byId = campaignsOf(open);
            List<BoxInfo> shown = open.stream()
                    .filter(box -> box.getSource() != BoxSource.CAMPAIGN || isOn(byId.get(box.campaignId()), now))
                    .map(box -> info(box, byId))
                    .collect(Collectors.toList());
            return new RewardsInfo(shown, maker.calendar(player, now));
        });
    }

    /** Gives what is in the box. The player lock and claimed_at make sure that it is given once, also with two requests at once. */
    public ClaimResult claim(Long accountId, Long boxId) {
        return transactions.run(() -> {
            Player player = profiles.lockActive(accountId);
            Instant now = clock.instant();
            RewardBox box = boxes.findById(boxId).filter(b -> b.getAccountId().equals(accountId))
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REWARD_NOT_FOUND", "There's no such box"));
            if (box.isClaimed()) {
                throw refused("REWARD_CLAIMED", "This box was claimed already");
            }
            if (box.isExpired(now) || box.getSource() == BoxSource.CAMPAIGN && !isOn(campaigns.findById(box.campaignId()).orElse(null), now)) {
                throw refused("REWARD_EXPIRED", "This box can't be claimed any more");
            }
            if (!box.isOpen(now)) {
                throw refused("REWARD_NOT_YET", "This box can be claimed from " + box.getAvailableFrom());
            }
            box.claim(now);
            Received received = rewards.give(player, reward(box), WalletReason.REWARD, box.getId().toString());
            if (box.getSource() == BoxSource.DAILY_LOGIN) {
                maker.dailyClaimed(player, LocalDate.parse(box.getSourceRef()));
            }
            return new ClaimResult(box.getId(), received, wallets.info(player), progression.level(player));
        });
    }

    /** Every box of a player, newest first, for the admin. */
    public PageResponse<BoxInfo> history(Long accountId, PageQuery page) {
        profiles.get(accountId); // an unknown player is a 404, not an empty list
        List<RewardBox> rows = boxes.history(accountId, page.beforeId(), page.rows());
        Map<Long, RewardCampaign> byId = campaignsOf(rows);
        return page.answer(rows, box -> info(box, byId), RewardBox::getId);
    }

    /**
     * A box for one player from an admin, also for a banned player (it can claim it when it is back).
     *
     * @param player locked by the caller
     * @param auditId the row in the admin history: the box's ref
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public BoxInfo give(Player player, Reward reward, Instant expiresAt, long auditId) {
        profiles.checkLocked(player);
        RewardBox box = boxes.save(RewardBox.of(player.getAccountId(), BoxSource.ADMIN, Long.toString(auditId), json.write(reward.toJson()),
                expiresAt, clock.instant()));
        return info(box, Collections.emptyMap());
    }

    /**
     * The box of a guild contest for a player who took part (D181), in the transaction of the event inbox: once per player and
     * contest (the unique key), also for a banned player. A reward that isn't a gift (an item gone from the catalog since the contest
     * was saved) makes no box and an ERROR: the admin gives it by hand (POST /players/{id}/boxes), the player's other events go on.
     *
     * @return false if the player has it already, or if the reward isn't a gift
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean giveContest(long accountId, long contestId, Reward reward, Instant expiresAt) {
        String ref = Long.toString(contestId);
        if (boxes.existsByAccountIdAndSourceAndSourceRef(accountId, BoxSource.CONTEST, ref)) {
            return false;
        }
        try {
            rewards.checkGift(reward); // not transactional: its exception leaves the inbox's transaction as it is
        } catch (IllegalArgumentException e) {
            log.error("Contest {}: no box for account {}, its reward isn't a gift ({}). Give it from the admin API", contestId, accountId,
                    e.getMessage());
            return false;
        }
        boxes.save(RewardBox.of(accountId, BoxSource.CONTEST, ref, json.write(reward.toJson()), expiresAt, clock.instant()));
        return true;
    }

    private Reward reward(RewardBox box) {
        return Reward.read(json.tree(box.getReward()));
    }

    private BoxInfo info(RewardBox box, Map<Long, RewardCampaign> campaignsById) {
        RewardCampaign campaign = campaignsById.get(box.campaignId());
        return BoxInfo.of(box, reward(box), campaign == null ? null : CampaignInfo.texts(json, campaign.getName()));
    }

    private Map<Long, RewardCampaign> campaignsOf(List<RewardBox> list) {
        List<Long> ids = list.stream().map(RewardBox::campaignId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        return ids.isEmpty() ? Collections.emptyMap()
                : campaigns.findAllById(ids).stream().collect(Collectors.toMap(RewardCampaign::getId, Function.identity()));
    }

    /**
     * A campaign that an admin switched off stops its unclaimed boxes too, so a mistake can be stopped (D159). Its end counts as it
     * is now, also for a box that was made just before an admin moved the end.
     */
    private static boolean isOn(RewardCampaign campaign, Instant now) {
        return campaign != null && campaign.getEnabled() && campaign.getEndsAt().isAfter(now);
    }

    private static ApiException refused(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}

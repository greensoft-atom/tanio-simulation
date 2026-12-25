package io.tanio.lobby.admin.application;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.lobby.game.application.CcuHistory;
import io.tanio.lobby.game.application.CcuRow;
import io.tanio.lobby.game.application.GameNodes;
import io.tanio.lobby.game.application.KickResult;
import io.tanio.lobby.game.application.NodeStatus;
import io.tanio.lobby.game.application.NodeView;
import io.tanio.lobby.game.application.Place;
import io.tanio.lobby.play.application.PlayService;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** administration.md §4.5: game-servers, players online with the room reserve (D188), players per minute, kick. */
@Service
@RequiredArgsConstructor
public class AdminGameService {

    static final int MAX_CCU_DAYS = 31;

    private final GameNodes nodes;
    private final PlayService play;
    private final CcuHistory ccu;
    private final AdminAudit audit;
    private final Transactions transactions;
    private final Clock clock;

    public OnlineInfo online() {
        Map<String, Integer> byMode = new TreeMap<>();
        Map<Integer, Integer> perNode = new TreeMap<>();
        int waiting = 0;
        List<Place> inGame = nodes.inGame();
        for (Place p : inGame) {
            byMode.merge(p.getMode(), 1, Integer::sum);
            perNode.merge(p.getNode(), 1, Integer::sum);
            waiting += p.isConnected() ? 0 : 1;
        }
        List<OnlineInfo.NodeCount> byNode = new ArrayList<>();
        for (NodeView view : nodes.nodes()) {
            NodeStatus status = view.getStatus();
            int id = view.getNode().getId();
            byNode.add(new OnlineInfo.NodeCount(id, view.isUp(), perNode.getOrDefault(id, 0),
                    view.isUp() && status != null ? status.getBots() : 0, view.isUp() && status != null ? status.getRooms().size() : 0));
        }
        return new OnlineInfo(inGame.size(), waiting, byMode, byNode, play.reserveState());
    }

    public PlayerPlaceInfo place(long accountId) {
        Optional<Place> found = nodes.place(accountId);
        if (!found.isPresent()) {
            return new PlayerPlaceInfo(accountId, false, false, null, null, null, null, null);
        }
        Place p = found.get();
        return new PlayerPlaceInfo(accountId, !p.isTicket(), p.isTicket(), p.getNode(), p.getRoomId(), p.getMode(),
                p.isTicket() ? null : p.isConnected(), p.getSince());
    }

    public List<NodeInfo> rooms() {
        List<NodeInfo> result = new ArrayList<>();
        for (NodeView view : nodes.nodes()) {
            result.add(new NodeInfo(view.getNode().getId(), view.getNode().getUrl(), view.getNode().wsPath(), view.isUp(),
                    view.getFailures(), view.getLastSeenAt(), view.getRawStatus()));
        }
        return result;
    }

    public List<CcuRow> ccu(int days) {
        if (days < 1 || days > MAX_CCU_DAYS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "days: 1 to " + MAX_CCU_DAYS);
        }
        return ccu.since(clock.instant().minus(Duration.ofDays(days)));
    }

    /** The life ends with KICKED and is saved; the player may come back (to stop that: a ban in identity). */
    public KickInfo kick(AdminCall by, long accountId) {
        KickResult result = nodes.kick(accountId, "ADMIN");
        transactions.run(() -> {
            audit.write(by, "PLAYER_KICK", "ACCOUNT", accountId, "foundOn", result.getFoundOn(), "failedOn", result.getFailedOn());
        });
        return new KickInfo(accountId, result.isFound(), result.getFoundOn(), result.getFailedOn());
    }
}

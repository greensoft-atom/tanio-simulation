package io.tanio.lobby.live.application;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.stereotype.Component;

/**
 * The open sockets, at most one per account (lobby.md §2), and the frames sent to them: {t, rid, d} as JSON (§3). Other modules
 * push through {@link #push}.
 */
@Component
@RequiredArgsConstructor
public class Sockets {

    private final ObjectMapper json;
    private final ConcurrentHashMap<Long, LiveSocket> byAccount = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LiveSocket> byConnection = new ConcurrentHashMap<>();

    /** A push to one player, if it has a socket. */
    public void push(long accountId, String type, Object data) {
        LiveSocket socket = byAccount.get(accountId);
        if (socket != null) {
            socket.send(encode(new Frame(type, null, data)));
        }
    }

    /** The same push to many players: encoded once. */
    public void push(Collection<Long> accountIds, String type, Object data) {
        String text = null;
        for (Long accountId : accountIds) {
            LiveSocket socket = byAccount.get(accountId);
            if (socket != null) {
                if (text == null) {
                    text = encode(new Frame(type, null, data));
                }
                socket.send(text);
            }
        }
    }

    public void pushToAll(String type, Object data) {
        String text = encode(new Frame(type, null, data));
        for (LiveSocket socket : byAccount.values()) {
            socket.send(text);
        }
    }

    public boolean isOnline(long accountId) {
        return byAccount.containsKey(accountId);
    }

    public int count() {
        return byAccount.size();
    }

    /** @return the socket this one replaces (the same account), or null */
    LiveSocket add(LiveSocket socket) {
        byConnection.put(socket.id(), socket);
        return byAccount.put(socket.getAccountId(), socket);
    }

    /** Forgets a closed socket; a newer socket of the account (4409) stays. */
    void remove(LiveSocket socket) {
        byConnection.remove(socket.id());
        byAccount.remove(socket.getAccountId(), socket);
    }

    LiveSocket byConnection(String connectionId) {
        return byConnection.get(connectionId);
    }

    LiveSocket byAccount(long accountId) {
        return byAccount.get(accountId);
    }

    List<LiveSocket> all() {
        return new ArrayList<>(byAccount.values());
    }

    /** The first frame of a socket; what was pushed to it meanwhile follows. */
    void hello(LiveSocket socket, Object data) {
        socket.sendFirst(encode(new Frame("hello", null, data)));
    }

    void send(LiveSocket socket, String type, Object data) {
        socket.send(encode(new Frame(type, null, data)));
    }

    void ok(LiveSocket socket, Long rid, Object data) {
        if (rid != null) {
            socket.send(encode(new Frame("ok", rid, data)));
        }
    }

    void error(LiveSocket socket, Long rid, String code, String message) {
        error(socket, rid, code, message, null);
    }

    /** @param accountIds for PARTY_NOT_READY: who isn't ready; else null */
    void error(LiveSocket socket, Long rid, String code, String message, List<Long> accountIds) {
        socket.send(encode(new Frame("error", rid, new ErrorData(code, message, accountIds))));
    }

    private String encode(Frame frame) {
        try {
            return json.writeValueAsString(frame);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("A frame of type " + frame.getT() + " can't be written as JSON", e);
        }
    }

    /** One message: type, request id (only in answers), data. */
    @Value
    @JsonInclude(JsonInclude.Include.NON_NULL)
    static class Frame {
        String t;
        Long rid;
        Object d;
    }

    @Value
    @JsonInclude(JsonInclude.Include.NON_NULL)
    static class ErrorData {
        String code;
        String message;
        List<Long> accountIds;
    }
}

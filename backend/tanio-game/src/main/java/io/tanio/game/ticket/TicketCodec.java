package io.tanio.game.ticket;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import io.tanio.game.data.Mode;
import io.tanio.game.data.Stat;
import io.tanio.game.data.Stats;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.ticket.TicketException.Reason;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Signs and reads join tickets: a JWT with HS256 and the claims of lobby.md §4.2. The lobby and the game-servers share the secret
 * (setting tanio.game.ticket-secret). Thread-safe.
 */
public final class TicketCodec {

    /** HS256 needs a key of at least 256 bits. */
    public static final int MIN_SECRET_BYTES = 32;

    private static final JWSHeader HEADER = new JWSHeader(JWSAlgorithm.HS256);

    private static final String NODE = "node";
    private static final String ROOM = "room";
    private static final String MODE = "mode";
    private static final String NICK = "nick";
    private static final String TAG = "tag";
    private static final String LEVEL = "lvl";
    private static final String VIP = "vip";
    private static final String STARS = "stars";
    private static final String BONUS = "bonus";
    private static final String CLASSES = "cls";
    private static final String LOOK = "look";
    private static final String AVATAR = "avatar";
    private static final String CANNON_SHAPE = "cannonShape";
    private static final String SKIN = "skin";
    private static final String ITEMS = "items";
    private static final String GUILD = "guild";
    private static final String GUILD_TAG = "gtag";
    /** A guild tag has 2 to 4 characters (guild.md §1); a little room for later. */
    private static final int MAX_GUILD_TAG = 8;
    private static final String GUILD_ROLE = "grole";
    private static final int MAX_GUILD_ROLE = 16;
    /** At most so many kinds of equipment, each code at most so long, each count at most 255 (a u8 on the wire). */
    private static final int MAX_ITEM_KINDS = 8;
    private static final int MAX_ITEM_CODE = 40;
    private static final int MAX_ITEM_COUNT = 255;

    private static final long MAX_CLASS_MASK = 0xFFFF_FFFFL;

    private final MACSigner signer;
    private final MACVerifier verifier;

    public TicketCodec(String secret) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        if (key.length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException("the ticket secret needs at least " + MIN_SECRET_BYTES + " bytes");
        }
        try {
            signer = new MACSigner(key);
            verifier = new MACVerifier(key);
        } catch (JOSEException e) {
            throw new IllegalArgumentException("the ticket secret can't be used: " + e.getMessage(), e);
        }
    }

    public String sign(JoinTicket ticket) {
        Map<String, Object> look = new LinkedHashMap<>();
        look.put(AVATAR, ticket.getLook().getAvatar());
        look.put(CANNON_SHAPE, ticket.getLook().getCannonShape());
        look.put(SKIN, ticket.getLook().getSkin());

        List<Double> bonus = new ArrayList<>();
        for (double value : ticket.getBonusPct().toArray()) {
            bonus.add(value);
        }

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .jwtID(ticket.getId())
                .subject(Long.toString(ticket.getAccountId()))
                .issueTime(Date.from(ticket.getIssuedAt()))
                .expirationTime(Date.from(ticket.getExpiresAt()))
                .claim(NODE, ticket.getNode())
                .claim(ROOM, ticket.getRoomId())
                .claim(MODE, ticket.getMode().name())
                .claim(NICK, ticket.getNickname())
                .claim(TAG, ticket.getTag())
                .claim(LEVEL, ticket.getLevel())
                .claim(VIP, ticket.getVipLevel())
                .claim(STARS, ticket.getStars())
                .claim(BONUS, bonus)
                .claim(CLASSES, ticket.getClassMask())
                .claim(LOOK, look)
                .claim(ITEMS, new LinkedHashMap<>(ticket.getItems()))
                .claim(GUILD, ticket.getGuildId())
                .claim(GUILD_TAG, ticket.getGuildTag())
                .claim(GUILD_ROLE, ticket.getGuildRole())
                .build();
        SignedJWT jwt = new SignedJWT(HEADER, claims);
        try {
            jwt.sign(signer);
        } catch (JOSEException e) {
            throw new IllegalStateException("can't sign a ticket", e);
        }
        return jwt.serialize();
    }

    /**
     * Checks the signature and the time, then reads the claims.
     *
     * @throws TicketException INVALID for anything but a good ticket of ours, EXPIRED when its time is over
     */
    public JoinTicket read(String token, Instant now) throws TicketException {
        if (token.length() > Protocol.MAX_TICKET) {
            throw new TicketException(Reason.INVALID, "the ticket is longer than " + Protocol.MAX_TICKET);
        }
        JWTClaimsSet claims;
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm())) {
                throw new TicketException(Reason.INVALID, "the ticket isn't signed with HS256");
            }
            if (!jwt.verify(verifier)) {
                throw new TicketException(Reason.INVALID, "wrong signature");
            }
            claims = jwt.getJWTClaimsSet();
        } catch (ParseException | JOSEException e) {
            throw new TicketException(Reason.INVALID, "not a ticket: " + e.getMessage(), e);
        }

        JoinTicket ticket = toTicket(claims);
        if (!now.isBefore(ticket.getExpiresAt())) {
            throw new TicketException(Reason.EXPIRED, "the ticket expired at " + ticket.getExpiresAt());
        }
        return ticket;
    }

    private static JoinTicket toTicket(JWTClaimsSet claims) throws TicketException {
        try {
            Mode mode = Mode.ofName(string(claims, MODE));
            if (mode == null) {
                throw invalid("unknown mode " + claims.getClaim(MODE));
            }
            long classMask = number(claims, CLASSES).longValue();
            if (classMask < 0 || classMask > MAX_CLASS_MASK) {
                throw invalid("cls isn't a 32-bit mask");
            }
            return JoinTicket.builder()
                    .id(required(claims.getJWTID(), "jti"))
                    .accountId(Long.parseLong(required(claims.getSubject(), "sub")))
                    .issuedAt(required(claims.getIssueTime(), "iat").toInstant())
                    .expiresAt(required(claims.getExpirationTime(), "exp").toInstant())
                    .node(number(claims, NODE).intValue())
                    .roomId(string(claims, ROOM))
                    .mode(mode)
                    .nickname(string(claims, NICK))
                    .tag(number(claims, TAG).intValue())
                    .level(number(claims, LEVEL).intValue())
                    .vipLevel(number(claims, VIP).intValue())
                    .stars(number(claims, STARS).intValue())
                    .bonusPct(bonus(claims))
                    .classMask(classMask)
                    .look(look(claims))
                    .items(items(claims))
                    .guildId(guildId(claims))
                    .guildTag(guildTag(claims))
                    .guildRole(guildRole(claims))
                    .build();
        } catch (ParseException | NumberFormatException | ClassCastException e) {
            throw invalid("wrong claims: " + e.getMessage());
        }
    }

    private static Stats bonus(JWTClaimsSet claims) throws ParseException, TicketException {
        List<Object> list = required(claims.getListClaim(BONUS), BONUS);
        if (list.size() != Stat.values().length) {
            throw invalid("bonus needs " + Stat.values().length + " numbers");
        }
        double[] values = new double[list.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = ((Number) required(list.get(i), BONUS)).doubleValue();
        }
        return Stats.of(values);
    }

    private static JoinTicket.Look look(JWTClaimsSet claims) throws ParseException, TicketException {
        Map<String, Object> look = required(claims.getJSONObjectClaim(LOOK), LOOK);
        return new JoinTicket.Look(
                (String) required(look.get(AVATAR), AVATAR),
                (String) required(look.get(CANNON_SHAPE), CANNON_SHAPE),
                (String) required(look.get(SKIN), SKIN));
    }

    /** Missing in tickets of a lobby older than step 3d: no equipment. */
    private static Map<String, Integer> items(JWTClaimsSet claims) throws ParseException, TicketException {
        Map<String, Object> items = claims.getJSONObjectClaim(ITEMS);
        if (items == null) {
            return Collections.emptyMap();
        }
        if (items.size() > MAX_ITEM_KINDS) {
            throw invalid("items: at most " + MAX_ITEM_KINDS + " kinds");
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : items.entrySet()) {
            if (!(e.getValue() instanceof Number)) {
                throw invalid("items: " + e.getKey() + " isn't a number");
            }
            int count = ((Number) e.getValue()).intValue();
            if (e.getKey().isEmpty() || e.getKey().length() > MAX_ITEM_CODE || count < 0 || count > MAX_ITEM_COUNT) {
                throw invalid("items: a code of 1 to " + MAX_ITEM_CODE + " characters and a count of 0 to " + MAX_ITEM_COUNT);
            }
            counts.put(e.getKey(), count);
        }
        return Collections.unmodifiableMap(counts);
    }

    /** @return null without a guild */
    private static Long guildId(JWTClaimsSet claims) throws TicketException {
        Object value = claims.getClaim(GUILD);
        if (value == null) {
            return null;
        }
        if (!(value instanceof Number) || ((Number) value).longValue() <= 0) {
            throw invalid(GUILD + ": a guild id above 0");
        }
        return ((Number) value).longValue();
    }

    /** @return null without a guild */
    private static String guildTag(JWTClaimsSet claims) throws ParseException, TicketException {
        String tag = claims.getStringClaim(GUILD_TAG);
        if (tag != null && (tag.isEmpty() || tag.length() > MAX_GUILD_TAG)) {
            throw invalid(GUILD_TAG + ": 1 to " + MAX_GUILD_TAG + " characters");
        }
        return tag;
    }

    /** @return null without a guild */
    private static String guildRole(JWTClaimsSet claims) throws ParseException, TicketException {
        String role = claims.getStringClaim(GUILD_ROLE);
        if (role != null && (role.isEmpty() || role.length() > MAX_GUILD_ROLE)) {
            throw invalid(GUILD_ROLE + ": 1 to " + MAX_GUILD_ROLE + " characters");
        }
        return role;
    }

    private static String string(JWTClaimsSet claims, String name) throws ParseException, TicketException {
        return required(claims.getStringClaim(name), name);
    }

    private static Number number(JWTClaimsSet claims, String name) throws TicketException {
        Object value = required(claims.getClaim(name), name);
        if (!(value instanceof Number)) {
            throw invalid(name + " isn't a number");
        }
        return (Number) value;
    }

    private static <T> T required(T value, String name) throws TicketException {
        if (value == null) {
            throw invalid("no " + name);
        }
        return value;
    }

    private static TicketException invalid(String message) {
        return new TicketException(Reason.INVALID, message);
    }
}

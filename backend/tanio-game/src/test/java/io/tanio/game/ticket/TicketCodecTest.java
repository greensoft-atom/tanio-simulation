package io.tanio.game.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import io.tanio.game.data.Mode;
import io.tanio.game.data.Stats;
import io.tanio.game.protocol.Codes;
import io.tanio.game.ticket.TicketException.Reason;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class TicketCodecTest {

    private static final String SECRET = "the-ticket-secret-of-the-tests-0123456789";
    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");

    private final TicketCodec codec = new TicketCodec(SECRET);

    static JoinTicket ticket() {
        return JoinTicket.builder()
                .id("0190f3c4-5b6e-7c3a-9d2e-1f4a5b6c7d8e")
                .accountId(42)
                .issuedAt(NOW)
                .expiresAt(NOW.plus(JoinTicket.LIFETIME))
                .node(1)
                .roomId("1-17")
                .mode(Mode.FFA)
                .nickname("탱크Hero")
                .tag(1234)
                .level(31)
                .vipLevel(1)
                .stars(1)
                .bonusPct(Stats.of(6, 0, 2, 4, 6, 4, 2, 0.5))
                .classMask(0x8000_01FFL)
                .look(new JoinTicket.Look("", "CANNON_Gold", "SKIN_Tiger"))
                .items(items("MINE", 5, "SCOPE", 2))
                .guildId(77L)
                .guildTag("탱크")
                .guildRole("VICE")
                .build();
    }

    private static Map<String, Integer> items(Object... codesAndCounts) {
        Map<String, Integer> items = new LinkedHashMap<>();
        for (int i = 0; i < codesAndCounts.length; i += 2) {
            items.put((String) codesAndCounts[i], (Integer) codesAndCounts[i + 1]);
        }
        return items;
    }

    @Test
    void aTicketIsReadAsItWasSigned() throws TicketException {
        String token = codec.sign(ticket());

        assertThat(codec.read(token, NOW.plusSeconds(29))).isEqualTo(ticket());
        assertThat(token.length()).as("about 600 bytes (lobby.md §4.2)").isBetween(400, 800);
    }

    @Test
    void theTimeIsOverAfter30Seconds() {
        String token = codec.sign(ticket());

        assertRefused(() -> codec.read(token, NOW.plusSeconds(30)), Reason.EXPIRED, Codes.Refuse.TICKET_EXPIRED);
    }

    @Test
    void aTicketOfAnotherSecretIsInvalid() {
        String token = new TicketCodec("another-secret-with-more-than-32-bytes-!!").sign(ticket());

        assertRefused(() -> codec.read(token, NOW), Reason.INVALID, Codes.Refuse.TICKET_INVALID);
    }

    @Test
    void aChangedTicketIsInvalid() {
        String[] parts = codec.sign(ticket()).split("\\.");
        String claims = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8).replace("\"sub\":\"42\"",
                "\"sub\":\"43\"");
        String changed = parts[0] + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(claims.getBytes(StandardCharsets.UTF_8))
                + "." + parts[2];

        assertThat(claims).contains("\"sub\":\"43\"");
        assertRefused(() -> codec.read(changed, NOW), Reason.INVALID, Codes.Refuse.TICKET_INVALID);
    }

    @Test
    void textsThatAreNoTicketsAreInvalid() {
        for (String token : new String[] {"", "abc", "a.b.c", "eyJhbGciOiJub25lIn0.eyJzdWIiOiI0MiJ9.", repeat('x', 3000)}) {
            assertRefused(() -> codec.read(token, NOW), Reason.INVALID, Codes.Refuse.TICKET_INVALID);
        }
    }

    @Test
    void onlyHs256IsAccepted() throws JOSEException {
        String longSecret = repeat('k', 64);
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS512), new JWTClaimsSet.Builder().subject("42").build());
        jwt.sign(new MACSigner(longSecret.getBytes(StandardCharsets.UTF_8)));

        assertRefused(() -> new TicketCodec(longSecret).read(jwt.serialize(), NOW), Reason.INVALID, Codes.Refuse.TICKET_INVALID);
    }

    @Test
    void aSignedTicketWithoutAClaimIsInvalid() throws JOSEException, ParseException {
        JWTClaimsSet claims = SignedJWT.parse(codec.sign(ticket())).getJWTClaimsSet();
        JWTClaimsSet withoutRoom = new JWTClaimsSet.Builder(claims).claim("room", null).build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), withoutRoom);
        jwt.sign(new MACSigner(SECRET.getBytes(StandardCharsets.UTF_8)));

        assertThatThrownBy(() -> codec.read(jwt.serialize(), NOW))
                .isInstanceOf(TicketException.class)
                .hasMessage("no room");
    }

    @Test
    void aTicketOfAnOlderLobbyHasNoEquipmentAndBadCountsAreInvalid() throws Exception {
        JWTClaimsSet claims = SignedJWT.parse(codec.sign(ticket())).getJWTClaimsSet();
        assertThat(codec.read(sign(new JWTClaimsSet.Builder(claims).claim("items", null).build()), NOW).getItems()).isEmpty();
        assertThat(codec.read(codec.sign(ticket().toBuilder().items(items()).build()), NOW).getItems()).isEmpty();

        assertThatThrownBy(() -> codec.read(sign(new JWTClaimsSet.Builder(claims).claim("items", items("MINE", 256)).build()), NOW))
                .isInstanceOf(TicketException.class).hasMessageContaining("items: a code of 1 to 40 characters and a count of 0 to 255");
        assertThatThrownBy(() -> codec.read(sign(new JWTClaimsSet.Builder(claims).claim("items", Collections.singletonMap("MINE", "5"))
                .build()), NOW)).isInstanceOf(TicketException.class).hasMessageContaining("items: MINE isn't a number");
    }

    @Test
    void aTicketWithoutAGuildHasNoGuildClaimsAndBadGuildClaimsAreInvalid() throws Exception {
        assertThat(codec.read(codec.sign(ticket()), NOW).isGuildCommander()).as("a vice").isTrue();
        assertThat(ticket().toBuilder().guildRole("MEMBER").build().isGuildCommander()).isFalse();
        assertThat(ticket().toBuilder().guildRole("CAPTAIN").build().isGuildCommander()).as("a role of a newer lobby").isFalse();

        String token = codec.sign(ticket().toBuilder().guildId(null).guildTag(null).guildRole(null).build());
        JWTClaimsSet claims = SignedJWT.parse(token).getJWTClaimsSet();
        assertThat(claims.getClaims()).as("no guild: nothing in the token").doesNotContainKeys("guild", "gtag", "grole");
        JoinTicket read = codec.read(token, NOW);
        assertThat(read.getGuildId()).isNull();
        assertThat(read.getGuildTag()).isNull();
        assertThat(read.getGuildRole()).isNull();
        assertThat(read.isGuildCommander()).isFalse();

        assertThatThrownBy(() -> codec.read(sign(new JWTClaimsSet.Builder(claims).claim("guild", 0).build()), NOW))
                .isInstanceOf(TicketException.class).hasMessageContaining("guild: a guild id above 0");
        assertThatThrownBy(() -> codec.read(sign(new JWTClaimsSet.Builder(claims).claim("gtag", "TOOLONGTAG").build()), NOW))
                .isInstanceOf(TicketException.class).hasMessageContaining("gtag: 1 to 8 characters");
        assertThatThrownBy(() -> codec.read(sign(new JWTClaimsSet.Builder(claims).claim("grole", "").build()), NOW))
                .isInstanceOf(TicketException.class).hasMessageContaining("grole: 1 to 16 characters");
    }

    private static String sign(JWTClaimsSet claims) throws JOSEException {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(SECRET.getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
    }

    @Test
    void theSecretNeedsAtLeast32Bytes() {
        assertThatThrownBy(() -> new TicketCodec(repeat('s', 31))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void partsOfASecondAreLost() throws TicketException {
        JoinTicket ticket = ticket().toBuilder().issuedAt(NOW.plusMillis(700)).build();

        assertThat(codec.read(codec.sign(ticket), NOW).getIssuedAt()).isEqualTo(NOW);
    }

    @Test
    void theUnlockedClasses() {
        JoinTicket ticket = ticket();

        assertThat(ticket.hasClass(0)).isTrue();
        assertThat(ticket.hasClass(8)).isTrue();
        assertThat(ticket.hasClass(9)).isFalse();
        assertThat(ticket.hasClass(31)).isTrue();
        assertThat(ticket.hasClass(32)).isFalse();
        assertThat(ticket.hasClass(-1)).isFalse();
    }

    private static void assertRefused(ThrowingCallable read, Reason reason, Codes.Refuse refuse) {
        assertThatThrownBy(read).isInstanceOfSatisfying(TicketException.class, e -> {
            assertThat(e.reason()).isEqualTo(reason);
            assertThat(e.refuse()).isEqualTo(refuse);
        });
    }

    private static String repeat(char c, int count) {
        char[] chars = new char[count];
        Arrays.fill(chars, c);
        return new String(chars);
    }
}

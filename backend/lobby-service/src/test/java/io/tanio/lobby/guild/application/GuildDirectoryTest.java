package io.tanio.lobby.guild.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tanio.lobby.guild.domain.GuildMemberRepository;
import io.tanio.lobby.guild.domain.GuildMemberRepository.ActiveMember;
import io.tanio.lobby.guild.domain.GuildRole;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** A refresh that fails leaves the accounts without a guild for seconds, not until the reload of 10 minutes (D190). */
class GuildDirectoryTest {

    private boolean down;
    private final List<ActiveMember> rows = new ArrayList<>();

    @SuppressWarnings("unchecked")
    private final GuildMemberRepository repository = (GuildMemberRepository) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[] {GuildMemberRepository.class}, (proxy, method, args) -> {
                if (!method.getName().equals("activeOf")) {
                    throw new UnsupportedOperationException(method.getName());
                }
                if (down) {
                    throw new IllegalStateException("the database doesn't answer");
                }
                Collection<Long> ids = (Collection<Long>) args[0];
                return rows.stream().filter(r -> ids.contains(r.getAccountId())).collect(Collectors.toList());
            });

    @Test
    void aRefreshThatFailedIsReadAgainWithinSeconds() {
        GuildDirectory directory = new GuildDirectory(repository, null);
        rows.add(member(7, 70));
        directory.refresh(70, Collections.singletonList(7L));
        assertThat(directory.of(7).getGuildId()).isEqualTo(70);

        down = true;
        rows.add(member(8, 70));
        assertThatThrownBy(() -> directory.refresh(70, Collections.singletonList(8L))).isInstanceOf(IllegalStateException.class);
        assertThat(directory.of(7)).as("rather no guild for a few seconds than old rights").isNull();
        directory.retry();
        assertThat(directory.of(7)).as("still down").isNull();

        down = false;
        directory.retry();
        assertThat(directory.of(7).getGuildId()).isEqualTo(70);
        assertThat(directory.members(70)).containsExactlyInAnyOrder(7L, 8L);
    }

    private static ActiveMember member(long accountId, long guildId) {
        return new ActiveMember() {
            @Override
            public Long getAccountId() {
                return accountId;
            }

            @Override
            public Long getGuildId() {
                return guildId;
            }

            @Override
            public GuildRole getRole() {
                return GuildRole.MEMBER;
            }

            @Override
            public String getTag() {
                return "TAG";
            }

            @Override
            public Instant getJoinedAt() {
                return Instant.EPOCH;
            }
        };
    }
}

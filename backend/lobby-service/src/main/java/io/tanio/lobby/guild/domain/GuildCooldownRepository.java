package io.tanio.lobby.guild.domain;

import org.springframework.data.jpa.repository.JpaRepository;

public interface GuildCooldownRepository extends JpaRepository<GuildCooldown, Long> {
}

package io.tanio.player.profile.domain;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BlockedWordRepository extends JpaRepository<BlockedWord, String> {
}

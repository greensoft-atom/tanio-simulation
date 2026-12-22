package io.tanio.ranking.boards.domain;

/** One row of a board with the card of its player, read with a native query. */
public interface BoardRow {

    Long getAccountId();

    Long getValue();

    String getNickname();

    Integer getTag();

    String getAvatar();

    Integer getLevel();
}

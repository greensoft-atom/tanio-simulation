package io.tanio.ranking.boards.domain;

/** A board, mode and period that has rows. */
public interface PeriodRow {

    String getBoard();

    String getMode();

    String getPeriodKey();
}

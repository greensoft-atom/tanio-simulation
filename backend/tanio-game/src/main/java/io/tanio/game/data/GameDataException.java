package io.tanio.game.data;

import java.util.List;

/** A game data file is missing, can't be read or breaks a rule. The message names the file and every problem. */
public class GameDataException extends RuntimeException {

    GameDataException(String message, Throwable cause) {
        super(message, cause);
    }

    GameDataException(List<String> problems) {
        super("The game data is broken:\n  " + String.join("\n  ", problems));
    }
}

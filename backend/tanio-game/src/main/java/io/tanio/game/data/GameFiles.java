package io.tanio.game.data;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import java.io.IOException;
import java.io.InputStream;

/** Reads the files of the folder gamedata on the class path. Strict: an unknown field (a typing mistake) is an error. */
final class GameFiles {

    static final String FOLDER = "/gamedata/";

    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY);

    /** Only to name a misspelled field, see {@link #unknownField}. */
    private static final ObjectMapper MISSING_NUMBERS_ALLOWED = JSON.copy()
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES);

    private GameFiles() {
    }

    static <T> T read(String file, Class<T> type) {
        try {
            return read(JSON, file, type);
        } catch (MismatchedInputException e) {
            UnrecognizedPropertyException unknown = unknownField(file, type);
            throw new GameDataException(cantRead(file, unknown != null ? unknown : e), e);
        } catch (IOException e) {
            throw new GameDataException(cantRead(file, e), e);
        }
    }

    /**
     * A misspelled field shows first as a missing number ("Cannot map null into type int"), because Jackson builds the object
     * before it looks at the unknown fields. Read once more without that rule, so that the message names the field.
     */
    private static UnrecognizedPropertyException unknownField(String file, Class<?> type) {
        try {
            read(MISSING_NUMBERS_ALLOWED, file, type);
        } catch (UnrecognizedPropertyException e) {
            return e;
        } catch (IOException | RuntimeException e) {
            // no unknown field: the first message is the right one
        }
        return null;
    }

    private static <T> T read(ObjectMapper mapper, String file, Class<T> type) throws IOException {
        try (InputStream in = GameFiles.class.getResourceAsStream(FOLDER + file)) {
            if (in == null) {
                throw new GameDataException("The game data file " + file + " is missing", null);
            }
            return mapper.readValue(in, type);
        }
    }

    private static String cantRead(String file, IOException e) {
        return "The game data file " + file + " can't be read: " + e.getMessage();
    }
}

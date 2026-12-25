package io.tanio.ranking;

import io.tanio.test.OpenApiFile;
import org.junit.jupiter.api.Test;

/** client/api/ranking.json is the player-facing part of this service's OpenAPI, the input of the C# client (D195). */
class OpenApiTest extends ApiTest {

    @Test
    void theFileOfTheCSharpClientIsWhatTheCodeMakes() throws Exception {
        OpenApiFile.check(mvc, "ranking");
    }
}

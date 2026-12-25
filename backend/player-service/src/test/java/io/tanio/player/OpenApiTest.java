package io.tanio.player;

import io.tanio.test.OpenApiFile;
import org.junit.jupiter.api.Test;

/** client/api/player.json is the player-facing part of this service's OpenAPI, the input of the C# client (D195). */
class OpenApiTest extends ApiTest {

    @Test
    void theFileOfTheCSharpClientIsWhatTheCodeMakes() throws Exception {
        OpenApiFile.check(mvc, "player", "/api/v1/payments/callback");
    }
}

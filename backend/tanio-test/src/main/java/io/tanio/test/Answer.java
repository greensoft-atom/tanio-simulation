package io.tanio.test;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Value;

/** One answer of a service: HTTP status and JSON body. */
@Value
public class Answer {

    int status;
    JsonNode body;

    /** @param field for example "wallet.blue" or "items.0.id" */
    public JsonNode at(String field) {
        return body.at("/" + field.replace('.', '/'));
    }

    public String text(String field) {
        return at(field).asText();
    }

    public String errorCode() {
        return text("error.code");
    }
}

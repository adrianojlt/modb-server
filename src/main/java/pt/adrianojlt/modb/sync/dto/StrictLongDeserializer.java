package pt.adrianojlt.modb.sync.dto;

import java.io.IOException;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.deser.std.StdScalarDeserializer;

/**
 * Accepts only a JSON integer. By default Jackson reads {@code ""} as null, {@code "123"} as 123 and 1.9 as 1.
 */
class StrictLongDeserializer extends StdScalarDeserializer<Long> {

    StrictLongDeserializer() {
        super(Long.class);
    }

    @Override
    public Long deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
            return (Long) context.handleUnexpectedToken(Long.class, parser);
        }

        return parser.getLongValue();
    }
}

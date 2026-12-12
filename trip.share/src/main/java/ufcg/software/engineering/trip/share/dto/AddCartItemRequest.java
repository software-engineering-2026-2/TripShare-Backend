package ufcg.software.engineering.trip.share.dto;

import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public record AddCartItemRequest(
        UUID placeId,
        String source,
        String externalId,
        @JsonDeserialize(using = AddCartItemRequest.DurationDeserializer.class) Integer durationMinutes,
        UUID dayId,
        @JsonDeserialize(using = AddCartItemRequest.StartTimeDeserializer.class) LocalTime startsAt,
        String confirmation) {

    static final class DurationDeserializer extends ValueDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Integer.class, "Duration must be an integer");
            }
            return parser.getIntValue();
        }
    }

    static final class StartTimeDeserializer extends ValueDeserializer<LocalTime> {
        @Override
        public LocalTime deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.hasToken(JsonToken.VALUE_STRING)) {
                String value = parser.getString();
                if (value.matches("[0-9]{2}:[0-9]{2}(?::[0-9]{2}(?:\\.[0-9]{1,6})?)?")) {
                    try {
                        return LocalTime.parse(value);
                    } catch (DateTimeParseException exception) {
                        throw context.weirdStringException(value, LocalTime.class, "Invalid local start time");
                    }
                }
            }
            return context.reportInputMismatch(LocalTime.class, "Use a local start time with up to six fractional digits");
        }
    }
}

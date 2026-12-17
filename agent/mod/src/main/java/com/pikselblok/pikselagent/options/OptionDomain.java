package com.pikselblok.pikselagent.options;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** What values an option accepts, in JSON terms, and the first check of a value before the game's own validator. */
sealed interface OptionDomain {
    /** Null when the value is acceptable. */
    @Nullable String problemWith(JsonElement value);

    void describeInto(JsonObject json);

    record Choices(List<JsonElement> allowed) implements OptionDomain {
        @Override
        public @Nullable String problemWith(JsonElement value) {
            return allowed.contains(value) ? null : "must be one of " + allowed;
        }

        @Override
        public void describeInto(JsonObject json) {
            JsonArray values = new JsonArray();
            allowed.forEach(values::add);
            json.add("allowed", values);
        }
    }

    record IntegerRange(int minimum, int maximum) implements OptionDomain {
        @Override
        public @Nullable String problemWith(JsonElement value) {
            if (!isNumber(value)) {
                return "must be an integer";
            }
            double number = value.getAsDouble();
            if (number != Math.rint(number)) {
                return "must be an integer, got " + value;
            }
            return number < minimum || number > maximum ? "must be between " + minimum + " and " + maximum : null;
        }

        @Override
        public void describeInto(JsonObject json) {
            json.addProperty("min", minimum);
            json.addProperty("max", maximum);
        }
    }

    record DecimalRange(double minimum, double maximum) implements OptionDomain {
        @Override
        public @Nullable String problemWith(JsonElement value) {
            if (!isNumber(value)) {
                return "must be a number";
            }
            double number = value.getAsDouble();
            return number < minimum || number > maximum ? "must be between " + minimum + " and " + maximum : null;
        }

        @Override
        public void describeInto(JsonObject json) {
            json.addProperty("min", minimum);
            json.addProperty("max", maximum);
        }
    }

    /** The game's own validator is the only judge (sliders with a mapped range, free text). */
    record Unbounded() implements OptionDomain {
        @Override
        public @Nullable String problemWith(JsonElement value) {
            return null;
        }

        @Override
        public void describeInto(JsonObject json) {}
    }

    private static boolean isNumber(JsonElement value) {
        return value instanceof JsonPrimitive primitive && primitive.isNumber();
    }
}

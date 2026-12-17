package com.pikselblok.pikselagent.options;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.OptionInstance;

/**
 * Derives the {@link OptionDomain} of an option from the value set the game declared for it. Only the public value
 * set records are inspected: the ValueSet and IntRangeBase interfaces are package-private before 26.2, so the value
 * set is held as Object.
 */
final class OptionDomainReader {
    private OptionDomainReader() {}

    static <T> OptionDomain read(OptionInstance<T> option) {
        Object values = option.values();
        if (values instanceof OptionInstance.Enum<?> choices) {
            return encodeAll(option, choices.values());
        }
        if (values instanceof OptionInstance.LazyEnum<?> choices) {
            return encodeAll(option, choices.values().get());
        }
        if (values instanceof OptionInstance.IntRange range) {
            return new OptionDomain.IntegerRange(range.minInclusive(), range.maxInclusive());
        }
        if (values instanceof OptionInstance.ClampingLazyMaxIntRange range) {
            return new OptionDomain.IntegerRange(range.minInclusive(), range.maxInclusive());
        }
        if (values == OptionInstance.UnitDouble.INSTANCE) {
            return new OptionDomain.DecimalRange(0.0, 1.0);
        }
        return new OptionDomain.Unbounded();
    }

    private static <T> OptionDomain encodeAll(OptionInstance<T> option, List<?> values) {
        List<JsonElement> encoded = new ArrayList<>();
        for (Object value : values) {
            encodeUnchecked(option, value).ifPresent(encoded::add);
        }
        return new OptionDomain.Choices(encoded);
    }

    // The value set of an option always holds values of the option's own type.
    @SuppressWarnings("unchecked")
    private static <T> Optional<JsonElement> encodeUnchecked(OptionInstance<T> option, Object value) {
        return option.codec().encodeStart(JsonOps.INSTANCE, (T) value).result();
    }
}

package io.tanio.game.data;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One number per stat, for example the base values of a class. In JSON an object with the stat names, like
 * {"maxHealth": 60, "reload": 1.5}. A stat that isn't named is 0; an unknown name is refused.
 */
public final class Stats {

    private final double[] values = new double[Stat.values().length];

    @JsonCreator
    Stats(Map<String, Double> byName) {
        for (Map.Entry<String, Double> entry : byName.entrySet()) {
            Stat stat = Stat.ofJsonName(entry.getKey());
            if (stat == null) {
                throw new IllegalArgumentException("unknown stat " + entry.getKey());
            }
            if (entry.getValue() == null) {
                throw new IllegalArgumentException("no value for " + entry.getKey());
            }
            values[stat.ordinal()] = entry.getValue();
        }
    }

    private Stats(double[] values) {
        System.arraycopy(values, 0, this.values, 0, this.values.length);
    }

    /** @param values one number per stat, in the order of {@link Stat} */
    public static Stats of(double... values) {
        if (values.length != Stat.values().length) {
            throw new IllegalArgumentException("need " + Stat.values().length + " numbers, got " + values.length);
        }
        return new Stats(values);
    }

    public double get(Stat stat) {
        return values[stat.ordinal()];
    }

    /** @return a copy, one number per stat in the order of {@link Stat} */
    public double[] toArray() {
        return values.clone();
    }

    @JsonValue
    Map<String, Double> byName() {
        Map<String, Double> result = new LinkedHashMap<>();
        for (Stat stat : Stat.values()) {
            result.put(stat.jsonName(), values[stat.ordinal()]);
        }
        return result;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Stats && Arrays.equals(values, ((Stats) other).values);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(values);
    }

    @Override
    public String toString() {
        return byName().toString();
    }
}

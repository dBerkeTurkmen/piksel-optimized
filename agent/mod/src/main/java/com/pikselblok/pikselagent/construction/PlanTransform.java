package com.pikselblok.pikselagent.construction;

import java.util.Locale;

/**
 * Mirror, then rotate clockwise (seen from above) around the plan origin, in the same order and direction as the
 * game's StructureTemplate.transform with pivot 0,0,0, so positions agree with BlockState.mirror(...).rotate(...).
 * left_right flips north/south (z), front_back flips east/west (x).
 */
record PlanTransform(int clockwiseQuarterTurns, Mirroring mirroring) {
    enum Mirroring {
        NONE,
        LEFT_RIGHT,
        FRONT_BACK;

        static Mirroring parse(String name) {
            try {
                return valueOf(name.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException("mirror must be none, left_right or front_back", exception);
            }
        }
    }

    static final PlanTransform IDENTITY = new PlanTransform(0, Mirroring.NONE);

    PlanTransform {
        if (clockwiseQuarterTurns < 0 || clockwiseQuarterTurns > 3) {
            throw new IllegalArgumentException("quarter turns must be 0-3");
        }
    }

    static PlanTransform of(int rotationDegrees, Mirroring mirroring) {
        if (rotationDegrees % 90 != 0) {
            throw new IllegalArgumentException("rotation must be 0, 90, 180 or 270");
        }
        return new PlanTransform(Math.floorMod(rotationDegrees / 90, 4), mirroring);
    }

    int x(int x, int z) {
        int mirroredX = mirroring == Mirroring.FRONT_BACK ? -x : x;
        int mirroredZ = mirroring == Mirroring.LEFT_RIGHT ? -z : z;
        return switch (clockwiseQuarterTurns) {
            case 1 -> -mirroredZ;
            case 2 -> -mirroredX;
            case 3 -> mirroredZ;
            default -> mirroredX;
        };
    }

    int z(int x, int z) {
        int mirroredX = mirroring == Mirroring.FRONT_BACK ? -x : x;
        int mirroredZ = mirroring == Mirroring.LEFT_RIGHT ? -z : z;
        return switch (clockwiseQuarterTurns) {
            case 1 -> mirroredX;
            case 2 -> -mirroredZ;
            case 3 -> -mirroredX;
            default -> mirroredZ;
        };
    }

    boolean isIdentity() {
        return clockwiseQuarterTurns == 0 && mirroring == Mirroring.NONE;
    }
}

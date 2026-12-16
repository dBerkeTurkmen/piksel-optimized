package com.pikselblok.pikselagent.pathfinding;

/** One step of a path: the block the feet end up in and the move that gets them there. */
public record PathNode(int x, int y, int z, PathMove move) {
    static long packKey(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }
}

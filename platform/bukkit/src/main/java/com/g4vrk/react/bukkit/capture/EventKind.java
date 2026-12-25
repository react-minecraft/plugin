package com.g4vrk.react.bukkit.capture;

/**
 * Numbers of the event format 1. A new kind needs a new format number.
 */
final class EventKind {

    static final int ANCHOR = 1;
    static final int MOVEMENT = 2;
    static final int TICK_END = 3;
    static final int INPUT = 4;
    static final int ATTACK = 5;
    static final int SWING = 6;
    static final int INTERACT = 7;
    static final int USE_ITEM = 8;
    static final int PLACEMENT = 9;
    static final int DIGGING = 10;
    static final int SLOT = 11;
    static final int WINDOW_CLICK = 12;
    static final int WINDOW_CLOSE = 13;
    static final int PLAYER_ACTION = 14;
    static final int MARKER_SENT = 20;
    static final int MARKER_ACKED = 21;
    static final int TARGET_APPEARED = 22;
    static final int TARGET_MOVED = 23;
    static final int TARGET_TELEPORTED = 24;
    static final int TARGET_REMOVED = 25;
    static final int TARGET_STATE = 26;
    static final int KNOCKBACK = 27;
    static final int TELEPORT = 28;
    static final int ENTITY_STATUS = 29;
    static final int BUNDLE = 30;
    static final int BLOCK_ACK = 31;
    static final int BLOCK_CHANGE = 32;
    static final int BLOCK_SNAPSHOT = 33;
    static final int WORLD = 34;
    static final int HELD_ITEM = 35;
    static final int GAP = 36;

    /**
     * Added to the kind of an inbound event another listener cancelled.
     */
    static final int CANCELLED = 0x80;

    private EventKind() {

    }

}

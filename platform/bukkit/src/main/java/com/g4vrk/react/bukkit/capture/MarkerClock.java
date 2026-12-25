package com.g4vrk.react.bukkit.capture;

import java.util.ArrayDeque;
import java.util.Iterator;

/**
 * Numbers the markers of one connection and matches their replies. The stream stores the
 * numbers, the packets carry ids from a range of their own.
 */
final class MarkerClock {

    static final int MAX_PENDING = 200;
    static final int WIDE_PREFIX = 0x52420000;
    static final int NARROW_FIRST = -28672;
    static final int NARROW_COUNT = 4096;

    private final ArrayDeque<Integer> pending = new ArrayDeque<>();
    private final boolean wide;

    private int sent;
    private int acked;

    MarkerClock(
            final boolean wide
    ) {

        this.wide = wide;

    }

    boolean wide() {

        return wide;

    }

    /**
     * Issues the next marker.
     *
     * @return its number, or 0 while too many markers are unanswered
     */
    int next() {

        if (pending.size() >= MAX_PENDING) {
            return 0;
        }
        pending.add(++sent);
        return sent;

    }

    int id(
            final int number
    ) {

        return wide ? WIDE_PREFIX | (number & 0xFFFF) : NARROW_FIRST + number % NARROW_COUNT;

    }

    boolean ownRange(
            final int id
    ) {

        if (wide) {
            return (id & 0xFFFF0000) == WIDE_PREFIX;
        }
        return id >= NARROW_FIRST && id < NARROW_FIRST + NARROW_COUNT;

    }

    /**
     * Matches a reply.
     *
     * @param id the id the client answered
     * @return the number of the answered marker, negated when it was not the oldest pending one,
     * or 0 when no pending marker has the id
     */
    int reply(
            final int id
    ) {

        boolean oldest = true;
        for (final Iterator<Integer> iterator = pending.iterator(); iterator.hasNext(); ) {
            final int number = iterator.next();
            if (id(number) == id) {
                iterator.remove();
                acked = number;
                return oldest ? number : -number;
            }
            oldest = false;
        }
        return 0;

    }

    int lastSent() {

        return sent;

    }

    int lastAcked() {

        return acked;

    }

}

package com.hvpn.app;

import java.util.List;
import java.util.Map;

/** Decides which server to use. Has no Android dependency. */
final class Selector {
    private Selector() {}

    /**
     * ids: available servers; delays: ms, or a value <= 0 for failed. Returns the id to use, or -1.
     * A pinned server wins. A working current server is kept unless another is clearly faster,
     * so the connection does not jump between similar servers.
     */
    static int choose(List<Integer> ids, Map<Integer, Long> delays, int current, int pinned) {
        if (ids.contains(pinned)) return pinned;
        int best = -1;
        long bestMs = Long.MAX_VALUE;
        for (int id : ids) {
            Long ms = delays.get(id);
            if (ms != null && ms > 0 && ms < bestMs) {
                best = id;
                bestMs = ms;
            }
        }
        if (ids.contains(current)) {
            if (best == -1) return current;
            Long now = delays.get(current);
            if (now != null && now > 0 && (bestMs > now * 7 / 10 || now - bestMs < 150)) return current;
        }
        if (best != -1) return best;
        return ids.isEmpty() ? -1 : ids.get(0);
    }
}

package io.tanio.game.protocol;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Reading and writing the simple lists of ids: vu n, then n numbers. */
final class Lists {

    private Lists() {
    }

    static List<Integer> u8s(PacketReader r) {
        int n = r.count();
        List<Integer> result = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            result.add(r.u8());
        }
        return Collections.unmodifiableList(result);
    }

    static List<Integer> u16s(PacketReader r) {
        int n = r.count();
        List<Integer> result = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            result.add(r.u16());
        }
        return Collections.unmodifiableList(result);
    }

    static void writeU8s(PacketWriter w, int type, List<Integer> ids) {
        w.begin(type);
        w.beginList();
        ids.forEach(w::u8);
        end(w, ids.size());
    }

    static void writeU16s(PacketWriter w, int type, List<Integer> ids) {
        w.begin(type);
        w.beginList();
        ids.forEach(w::u16);
        end(w, ids.size());
    }

    /** Ends a list message; an empty list removes the whole message. */
    static void end(PacketWriter w, int count) {
        if (count == 0) {
            w.cancel();
        } else {
            w.endList(count);
            w.end();
        }
    }
}

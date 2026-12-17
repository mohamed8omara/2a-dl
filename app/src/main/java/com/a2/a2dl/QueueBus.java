package com.a2.a2dl;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** In-process notification that the queue changed, so visible screens can refresh. */
public final class QueueBus {

    public interface Listener {
        void onQueueChanged();
    }

    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();

    private QueueBus() {
    }

    public static void add(Listener listener) {
        if (listener != null && !LISTENERS.contains(listener)) LISTENERS.add(listener);
    }

    public static void remove(Listener listener) {
        LISTENERS.remove(listener);
    }

    public static void notifyChanged() {
        for (Listener listener : LISTENERS) {
            try {
                listener.onQueueChanged();
            } catch (Throwable ignored) {
            }
        }
    }
}

package com.railsync.inventory;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
public class AvailabilityHub {
    private final ConcurrentHashMap<UUID, CopyOnWriteArrayList<Subscription>> subscriptions = new ConcurrentHashMap<>();

    public SseEmitter subscribe(UUID trainId, AvailabilitySignal filter) {
        SseEmitter emitter = new SseEmitter(0L);
        Subscription subscription = new Subscription(trainId, filter.journeyDate(), filter.fromStopOrder(),
                filter.toStopOrder(), emitter);
        subscriptions.computeIfAbsent(trainId, key -> new CopyOnWriteArrayList<>()).add(subscription);
        Runnable remove = () -> remove(subscription);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(error -> remove.run());
        try {
            emitter.send(SseEmitter.event().name("connected").data("RailSync availability stream connected"));
        } catch (IOException exception) {
            remove.run();
        }
        return emitter;
    }

    public void publish(AvailabilitySignal signal) {
        var listeners = subscriptions.get(signal.trainId());
        if (listeners == null) return;
        for (Subscription subscription : listeners) {
            if (!subscription.date().equals(signal.journeyDate())
                    || subscription.from() >= signal.toStopOrder()
                    || signal.fromStopOrder() >= subscription.to()) continue;
            try {
                subscription.emitter().send(SseEmitter.event().name("seat-availability-changed").data(signal));
            } catch (IOException exception) {
                remove(subscription);
            }
        }
    }

    private void remove(Subscription subscription) {
        CopyOnWriteArrayList<Subscription> listeners = subscriptions.get(subscription.trainId());
        if (listeners != null) {
            listeners.remove(subscription);
            if (listeners.isEmpty()) subscriptions.remove(subscription.trainId(), listeners);
        }
    }

    private record Subscription(UUID trainId, java.time.LocalDate date, int from, int to, SseEmitter emitter) { }
}

package com.github.elevator.infrastructure.adapter.web;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The one channel to the one page: at most one emitter is open at a time, and a new
 * connection replaces the previous one. Sending never fails for the caller: an event
 * which nobody can receive is dropped.
 */
@Slf4j
@Component
class OpenEmitter {

    private static final long NO_TIMEOUT = 0L;

    private final AtomicReference<SseEmitter> current = new AtomicReference<>();

    /**
     * Opens the channel of a page which has just connected, and closes the previous one.
     * The emitter may be sent to at once: what is sent before the controller has returned
     * it is kept and written, in order, when the response starts.
     */
    SseEmitter open() {
        SseEmitter emitter = new SseEmitter(NO_TIMEOUT);
        emitter.onCompletion(() -> current.compareAndSet(emitter, null));
        emitter.onError(e -> current.compareAndSet(emitter, null));

        SseEmitter previous = current.getAndSet(emitter);
        if (previous != null) {
            try {
                previous.complete();
            } catch (RuntimeException e) {
                log.debug("The previous connection was gone already", e);
            }
        }
        return emitter;
    }

    void send(String eventName, Object data) {
        SseEmitter emitter = current.get();
        if (emitter == null) {
            log.debug("No page is connected: the event '{}' is dropped", eventName);
            return;
        }
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data, MediaType.APPLICATION_JSON));
        } catch (IOException e) {
            current.compareAndSet(emitter, null);
            log.debug("The page is gone: the event '{}' is dropped", eventName, e);
        } catch (IllegalStateException e) {
            current.compareAndSet(emitter, null);
            log.warn("The event '{}' could not be sent", eventName, e);
        }
    }

}

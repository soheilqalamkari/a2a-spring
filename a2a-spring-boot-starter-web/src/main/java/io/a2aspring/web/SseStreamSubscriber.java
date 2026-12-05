package io.a2aspring.web;

import java.util.Objects;
import java.util.concurrent.Flow;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.a2aproject.sdk.jsonrpc.common.json.JsonUtil;
import org.a2aproject.sdk.jsonrpc.common.wrappers.SendStreamingMessageResponse;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;

/** Bridges an SDK stream to one HTTP response and releases the subscription when that response ends. */
final class SseStreamSubscriber implements Flow.Subscriber<SendStreamingMessageResponse> {
    private final ResponseBodyEmitter emitter;
    private final AtomicReference<Flow.Subscription> subscription = new AtomicReference<>();
    private final AtomicBoolean terminated = new AtomicBoolean();
    private final AtomicBoolean cancellationSent = new AtomicBoolean();
    private final Consumer<SendStreamingMessageResponse> responseObserver;
    private final Consumer<String> completionObserver;

    SseStreamSubscriber(ResponseBodyEmitter emitter) {
        this(emitter, ignored -> {}, ignored -> {});
    }

    SseStreamSubscriber(ResponseBodyEmitter emitter,
                        Consumer<SendStreamingMessageResponse> responseObserver,
                        Consumer<String> completionObserver) {
        this.emitter = Objects.requireNonNull(emitter, "emitter");
        this.responseObserver = Objects.requireNonNull(responseObserver, "responseObserver");
        this.completionObserver = Objects.requireNonNull(completionObserver, "completionObserver");
        emitter.onCompletion(() -> terminate("success", true));
        emitter.onTimeout(() -> terminate("timeout", true));
        emitter.onError(error -> terminate("error", true));
    }

    @Override
    public void onSubscribe(Flow.Subscription newSubscription) {
        Objects.requireNonNull(newSubscription, "subscription");
        if (!subscription.compareAndSet(null, newSubscription)) {
            newSubscription.cancel();
            return;
        }

        if (terminated.get()) {
            // Response termination may also observe this subscription; share its guard so
            // cancellation is sent only once across the race.
            cancelSubscription(newSubscription);
        } else {
            newSubscription.request(Long.MAX_VALUE);
        }
    }

    @Override
    public void onNext(SendStreamingMessageResponse response) {
        if (terminated.get()) {
            return;
        }
        try {
            responseObserver.accept(response);
            emitter.send("data: " + JsonUtil.toJson(response) + "\n\n", MediaType.TEXT_PLAIN);
        } catch (Exception exception) {
            terminate("error", true);
            emitter.completeWithError(exception);
        }
    }

    @Override
    public void onError(Throwable throwable) {
        if (terminate("error", false)) {
            emitter.completeWithError(throwable);
        }
    }

    @Override
    public void onComplete() {
        if (terminate("success", false)) {
            emitter.complete();
        }
    }

    private boolean terminate(String outcome, boolean cancel) {
        if (terminated.compareAndSet(false, true)) {
            Flow.Subscription current = subscription.get();
            if (cancel && current != null) {
                cancelSubscription(current);
            }
            try {
                completionObserver.accept(outcome);
            } catch (RuntimeException ignored) {
                // Observation must not change the stream lifecycle.
            }
            return true;
        }
        return false;
    }

    private void cancelSubscription(Flow.Subscription current) {
        if (cancellationSent.compareAndSet(false, true)) {
            current.cancel();
        }
    }
}

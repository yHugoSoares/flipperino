package com.flipperino.feed;

import com.flipperino.config.FlipperinoConfig;
import com.flipperino.market.FeedControl;
import com.google.gson.JsonObject;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * Reconnecting WebSocket client. Network callbacks are marshalled onto the supplied executor so
 * UI-facing listeners (chat/HUD) always run on the Minecraft client thread.
 */
public final class OpportunityFeedClient implements FeedControl {
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final int MAX_FRAME_CHARS = 2_000_000;

    private final Supplier<FlipperinoConfig> config;
    private final Consumer<FeedStatus> statusListener;
    private final Consumer<List<Opportunity>> snapshotListener;
    private final Consumer<Opportunity> opportunityListener;
    private final Logger logger;
    private final HttpClient httpClient;
    private final ScheduledExecutorService scheduler;
    private final ReconnectPolicy reconnectPolicy = ReconnectPolicy.defaults();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean reconnectScheduled = new AtomicBoolean(false);
    private final StringBuilder partialFrame = new StringBuilder();
    private final Executor uiExecutor;

    private volatile FeedStatus status = FeedStatus.STOPPED;
    private volatile WebSocket socket;
    private volatile boolean everConnected;
    private volatile long connectionGeneration;

    public OpportunityFeedClient(
            Supplier<FlipperinoConfig> config,
            Executor uiExecutor,
            Consumer<FeedStatus> statusListener,
            Consumer<List<Opportunity>> snapshotListener,
            Consumer<Opportunity> opportunityListener,
            Logger logger) {
        this.config = config;
        this.uiExecutor = uiExecutor;
        this.statusListener = statusListener;
        this.snapshotListener = snapshotListener;
        this.opportunityListener = opportunityListener;
        this.logger = logger;
        this.httpClient = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
        this.scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "flipperino-feed");
            thread.setDaemon(true);
            return thread;
        });
    }

    public FeedStatus status() {
        return status;
    }

    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        reconnectPolicy.reset();
        connect();
    }

    @Override
    public void refreshNow() {
        restart();
    }

    public void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        connectionGeneration++;
        reconnectScheduled.set(false);
        WebSocket current = socket;
        socket = null;
        if (current != null) {
            current.abort();
        }
        scheduler.shutdownNow();
        publishStatus(FeedStatus.STOPPED);
    }

    /** Reconnect with the current config; used by the settings screen after a save. */
    public void restart() {
        if (!running.get()) {
            start();
            return;
        }
        connectionGeneration++;
        reconnectScheduled.set(false);
        reconnectPolicy.reset();
        WebSocket current = socket;
        socket = null;
        if (current != null) {
            current.abort();
        }
        connect();
    }

    private void connect() {
        if (!running.get()) {
            return;
        }

        String url;
        try {
            url = FeedUrl.build(config.get());
        } catch (RuntimeException exception) {
            logger.warn("invalid feed URL; retrying later", exception);
            scheduleReconnect();
            return;
        }

        publishStatus(everConnected ? FeedStatus.RECONNECTING : FeedStatus.CONNECTING);
        logger.info("connecting to {}", url);
        long generation = ++connectionGeneration;

        try {
            httpClient.newWebSocketBuilder()
                    .connectTimeout(CONNECT_TIMEOUT)
                    .buildAsync(URI.create(url), new Listener(generation))
                    .whenComplete((webSocket, error) -> {
                        if (error != null) {
                            logger.warn("feed connection failed: {}", error.getMessage());
                            scheduleReconnect();
                        }
                    });
        } catch (RuntimeException exception) {
            logger.warn("feed connection could not be started", exception);
            scheduleReconnect();
        }
    }

    private void scheduleReconnect() {
        if (!running.get() || !reconnectScheduled.compareAndSet(false, true)) {
            return;
        }
        long delay = reconnectPolicy.nextDelayMillis(ThreadLocalRandom.current()::nextDouble);
        logger.info("reconnecting in {}ms (attempt {})", delay, reconnectPolicy.attempt());
        publishStatus(FeedStatus.RECONNECTING);
        scheduler.schedule(() -> {
            reconnectScheduled.set(false);
            connect();
        }, delay, TimeUnit.MILLISECONDS);
    }

    private void publishStatus(FeedStatus next) {
        if (status == next) {
            return;
        }
        status = next;
        runOnUi(() -> statusListener.accept(next));
    }

    private void runOnUi(Runnable task) {
        try {
            uiExecutor.execute(task);
        } catch (RuntimeException exception) {
            // Shutdown can race a final status update; never let that kill the network thread.
            logger.debug("UI executor rejected a task", exception);
        }
    }

    private void dispatchFrame(String text) {
        EnvelopeParser.Envelope envelope;
        try {
            envelope = EnvelopeParser.parse(text);
        } catch (EnvelopeParser.FeedParseException exception) {
            logger.warn("discarding malformed feed frame: {}", exception.getMessage());
            return;
        }

        switch (envelope.type()) {
            case "snapshot" -> {
                List<Opportunity> opportunities = EnvelopeParser.parseSnapshot(envelope.payload());
                runOnUi(() -> snapshotListener.accept(opportunities));
            }
            case "opportunity" -> {
                try {
                    Opportunity opportunity = EnvelopeParser.parseOpportunity(envelope.payload());
                    runOnUi(() -> opportunityListener.accept(opportunity));
                } catch (EnvelopeParser.FeedParseException exception) {
                    logger.warn("discarding malformed opportunity: {}", exception.getMessage());
                }
            }
            case "heartbeat" -> {
                // Liveness only; the socket close handler drives reconnect.
            }
            case "error" -> {
                JsonObject payload = envelope.payload();
                String message = payload.has("message") ? payload.get("message").getAsString() : "";
                logger.warn("feed error frame: {}", message);
            }
            default -> logger.debug("ignoring unknown frame type {}", envelope.type());
        }
    }

    private final class Listener implements WebSocket.Listener {
        private final long generation;

        private Listener(long generation) {
            this.generation = generation;
        }

        private boolean current() {
            return generation == connectionGeneration;
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            if (!current()) {
                webSocket.abort();
                return;
            }
            socket = webSocket;
            everConnected = true;
            reconnectPolicy.reset();
            publishStatus(FeedStatus.CONNECTED);
            logger.info("feed connected");
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            if (!current()) {
                return null;
            }
            synchronized (partialFrame) {
                partialFrame.append(data);
                if (partialFrame.length() > MAX_FRAME_CHARS) {
                    logger.warn("feed frame exceeded {} chars; reconnecting", MAX_FRAME_CHARS);
                    partialFrame.setLength(0);
                    webSocket.abort();
                    return null;
                }
                if (last) {
                    String frame = partialFrame.toString();
                    partialFrame.setLength(0);
                    try {
                        dispatchFrame(frame);
                    } catch (RuntimeException exception) {
                        logger.warn("discarding invalid feed frame: {}", exception.getMessage());
                    }
                }
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            if (!current()) {
                return null;
            }
            socket = null;
            synchronized (partialFrame) {
                partialFrame.setLength(0);
            }
            if (running.get()) {
                publishStatus(FeedStatus.DISCONNECTED);
                logger.info("feed closed ({}): {}", statusCode, reason);
                scheduleReconnect();
            }
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            if (!current()) {
                return;
            }
            socket = null;
            if (running.get()) {
                publishStatus(FeedStatus.DISCONNECTED);
                logger.warn("feed error: {}", error.getMessage());
                scheduleReconnect();
            }
        }
    }
}

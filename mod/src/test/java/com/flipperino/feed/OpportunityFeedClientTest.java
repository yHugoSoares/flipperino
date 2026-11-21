package com.flipperino.feed;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flipperino.config.FlipperinoConfig;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class OpportunityFeedClientTest {
    @Test
    void reportsConnectingThenRetryingWhenTheBackendIsDown() throws InterruptedException {
        FlipperinoConfig config = FlipperinoConfig.defaults();
        config.serverUrl = "ws://127.0.0.1:1/ws/opportunities";

        List<FeedStatus> statuses = new CopyOnWriteArrayList<>();
        CountDownLatch retrying = new CountDownLatch(1);
        Executor direct = Runnable::run;

        OpportunityFeedClient client = new OpportunityFeedClient(
                () -> config,
                direct,
                status -> {
                    statuses.add(status);
                    if (status == FeedStatus.RECONNECTING) {
                        retrying.countDown();
                    }
                },
                ignored -> {
                },
                ignored -> {
                },
                LoggerFactory.getLogger("flipperino-test"));

        client.start();
        try {
            assertTrue(retrying.await(5, TimeUnit.SECONDS));
            assertTrue(statuses.contains(FeedStatus.CONNECTING));
            assertTrue(statuses.contains(FeedStatus.RECONNECTING));
        } finally {
            client.stop();
        }
    }
}

package com.northstar.banking.interest;

import com.northstar.banking.common.BankProblem;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "bank.interest.automatic", havingValue = "true", matchIfMissing = true)
public class InterestScheduler {
    private static final Logger LOG = LoggerFactory.getLogger(InterestScheduler.class);
    private final InterestRuns runs;
    private final TaskScheduler scheduler;

    public InterestScheduler(InterestRuns runs, TaskScheduler scheduler) {
        this.runs = runs;
        this.scheduler = scheduler;
    }

    @EventListener(ApplicationReadyEvent.class)
    void onReady() { scheduler.schedule(this::catchUp, Instant.now()); }

    @Scheduled(initialDelayString = "PT5M", fixedDelayString = "PT5M")
    void catchUp() {
        try {
            runs.catchUp();
        } catch (BankProblem e) {
            if (!"INTEREST_BUSY".equals(e.code())) LOG.error("Interest catch-up failed", e);
        } catch (RuntimeException e) {
            LOG.error("Interest catch-up failed", e);
        }
    }
}

package com.campustrade.service;

import com.campustrade.mapper.TransactionMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name="orders.scheduling.enabled", matchIfMissing=true)
public class OrderExpiryJob {
    private static final Logger log = LoggerFactory.getLogger(OrderExpiryJob.class);
    private final TransactionMapper mapper;
    private final TransactionService orders;

    public OrderExpiryJob(TransactionMapper mapper, TransactionService orders) {
        this.mapper = mapper;
        this.orders = orders;
    }

    @Scheduled(fixedDelay = 10000)
    public void sweep() {
        long after = 0;
        while (true) {
            var batch = mapper.overdue(after);
            if (batch.isEmpty()) return;
            for (Long id : batch) {
                try {
                    // Each order runs in its own transaction on the service proxy.
                    orders.cancelExpired(id);
                } catch (RuntimeException e) {
                    log.warn("Could not expire order {}, retrying next sweep", id, e);
                }
                after = id;
            }
        }
    }
}

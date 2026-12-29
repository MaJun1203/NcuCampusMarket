package com.campustrade.service;

import jakarta.annotation.PreDestroy;
import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import redis.clients.jedis.Connection;
import redis.clients.jedis.JedisPooled;
import redis.clients.jedis.exceptions.JedisException;
import redis.clients.jedis.params.SetParams;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/** Optional burst suppression. Database reservation remains authoritative. */
@Component
public class PurchaseGate {
    private static final Logger log = LoggerFactory.getLogger(PurchaseGate.class);
    private static final String RELEASE =
        "if redis.call('get',KEYS[1])==ARGV[1] then return redis.call('del',KEYS[1]) else return 0 end";
    private final JedisPooled redis;
    private volatile long retryAt;

    public PurchaseGate(@Value("${MARKET_REDIS_URL:}") String url) {
        var pool = new GenericObjectPoolConfig<Connection>();
        pool.setMaxWait(Duration.ofMillis(100));
        redis = url.isBlank() ? null : new JedisPooled(pool, URI.create(url), 300);
    }

    public void enter(Long id) {
        if (redis == null || System.currentTimeMillis() < retryAt) return;
        String key = "ncu:purchase:" + id;
        String token = UUID.randomUUID().toString();
        try {
            if (!"OK".equals(redis.set(key, token, SetParams.setParams().nx().ex(10))))
                throw new IllegalStateException("该商品正在下单，请稍后刷新");
        } catch (JedisException e) {
            retryAt = System.currentTimeMillis() + 5000;
            log.warn("Redis unavailable, using database reservation only");
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                try {
                    redis.eval(RELEASE, List.of(key), List.of(token));
                } catch (JedisException e) {
                    log.warn("Purchase gate will expire by TTL");
                }
            }
        });
    }

    @PreDestroy public void close() { if (redis != null) redis.close(); }
}

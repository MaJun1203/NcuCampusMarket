package com.campustrade.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.concurrent.*;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={
    "spring.datasource.url=jdbc:h2:mem:market;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=TRANSACTION,USER;LOCK_TIMEOUT=10000",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.password=",
    "jwt.secret=isolated-test-only-secret-not-for-use","MARKET_REDIS_URL=${test.redis.url:}",
    "spring.sql.init.mode=never"
})
class OrderIntegrationTest {
    @Autowired TransactionService orders;
    @Autowired ProductService products;
    @Autowired JdbcTemplate db;
    @Autowired com.campustrade.mapper.ProductMapper mapper;

    @Test void completedSamplesUseSnapshot() {
        db.execute("CREATE TABLE IF NOT EXISTS category(id BIGINT PRIMARY KEY, name VARCHAR)");
        db.update("INSERT INTO category VALUES (7,'数码')");
        db.update("UPDATE product SET category_id=7,title='NCU-Pro',`condition`='全新'");
        Long id = orders.create(2L,1L);
        orders.updateStatus(2L,id,"PAID");
        orders.updateStatus(2L,id,"COMPLETED");
        db.update("UPDATE product SET title='其他',price=1");
        var samples = new PriceSamples(mapper, new com.fasterxml.jackson.databind.ObjectMapper(), "");
        var result = samples.collect("NCU pro","数码","全新",null);
        assertEquals("[189.00]", String.valueOf(result.get("completed")));
        assertEquals("[]", String.valueOf(samples.collect("NCU pro","数码","全新",1L).get("completed")));
    }

    @Test void marketPriceRejectsOutliers() {
        var result = new java.util.HashMap<String,Object>();
        MarketEstimate.apply(result, java.util.Map.of("campus", java.util.List.of(90,100,110,20000)));
        assertEquals(100.0,result.get("suggestedPrice"));
    }

    @BeforeEach void setup() {
        db.execute("DROP TABLE IF EXISTS `transaction`");
        db.execute("DROP TABLE IF EXISTS product");
        db.execute("""
            CREATE TABLE product(id BIGINT PRIMARY KEY,user_id BIGINT,category_id BIGINT,title VARCHAR(200),
            description VARCHAR, price DECIMAL(10,2),original_price DECIMAL(10,2),`condition` VARCHAR,
            images VARCHAR,status VARCHAR,view_count INT,create_time TIMESTAMP,update_time TIMESTAMP)
            """);
        db.execute("""
            CREATE TABLE `transaction`(id BIGINT AUTO_INCREMENT PRIMARY KEY,product_id BIGINT,
            seller_id BIGINT,buyer_id BIGINT,status VARCHAR,create_time TIMESTAMP, update_time TIMESTAMP,
            product_price DECIMAL(10,2),product_title VARCHAR,product_images VARCHAR,product_condition VARCHAR,
            product_category_id BIGINT, active_product_id BIGINT GENERATED ALWAYS AS
            (CASE WHEN status IN ('PENDING','PAID') THEN product_id ELSE NULL END) UNIQUE)
            """);
        db.update("INSERT INTO product(id,user_id,title,price,status) VALUES(1,1,'耳机',189,'SELLING')");
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="test.redis.live", matches="true")
    void redisGateHonorsExistingLock() {
        try (var client = new redis.clients.jedis.JedisPooled(java.net.URI.create(System.getProperty("test.redis.url")))) {
            String key = "ncu:purchase:1";
            assertEquals("OK", client.set(key, "other", redis.clients.jedis.params.SetParams.setParams().nx().ex(10)));
            assertThrows(IllegalStateException.class, () -> orders.create(2L,1L));
            assertEquals("other",client.get(key));
            client.del(key);
            orders.create(2L,1L);
            assertNull(client.get(key));
        }
    }

    @Test void concurrentBuyers() throws Exception {
        var start = new CountDownLatch(1);
        var workers = Executors.newFixedThreadPool(12);
        var results = new ArrayList<Future<Boolean>>();
        try {
            for (long i=2; i<=25; i++) {
                long buyer=i;
                results.add(workers.submit(()->{
                    start.await();
                    try { orders.create(buyer,1L); return true; }
                    catch (IllegalStateException ex) { assertTrue(ex.getMessage().contains("不可售") || ex.getMessage().contains("正在下单")); return false; }
                }));
            }
            start.countDown();
            int wins=0;
            for (var r : results) if (r.get(15,TimeUnit.SECONDS)) wins++;
            assertEquals(1,wins);
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM `transaction`",Integer.class));
        } finally { workers.shutdownNow(); }
    }

    @Test void rolesTransitionsAndPrice() {
        assertThrows(IllegalStateException.class,()->orders.create(1L,1L));
        Long id=orders.create(2L,1L);
        assertThrows(IllegalStateException.class,()->products.updateStatus(1L,1L,"SELLING"));
        assertThrows(IllegalStateException.class,()->products.moderateStatus(1L,"SELLING"));
        assertThrows(IllegalStateException.class,()->orders.updateStatus(2L,id,"COMPLETED"));
        assertThrows(IllegalArgumentException.class,()->orders.updateStatus(1L,id,"PAID"));
        assertThrows(IllegalArgumentException.class,()->orders.updateStatus(5L,id,"CANCELLED"));
        orders.updateStatus(2L,id,"PAID");
        assertThrows(IllegalStateException.class,()->orders.updateStatus(2L,id,"CANCELLED"));
        orders.updateStatus(2L,id,"COMPLETED");
        db.update("UPDATE product SET price=1");
        assertEquals(189,orders.getMyTransactions(1L,1,10).getRecords().get(0).getProductPrice().intValue());
    }

    @Test void staleCancellationCannotUnlockNextSale() {
        Long id=orders.create(2L,1L);
        orders.updateStatus(1L,id,"CANCELLED");
        orders.create(3L,1L);
        assertThrows(IllegalStateException.class,()->orders.updateStatus(2L,id,"CANCELLED"));
        assertThrows(IllegalStateException.class,()->orders.create(4L,1L));
    }

    @Test void failedInsertRollsBack() {
        db.execute("ALTER TABLE `transaction` ADD CHECK (buyer_id <> 2)");
        assertThrows(org.springframework.dao.DataAccessException.class,()->orders.create(2L,1L));
        assertNotNull(orders.create(3L,1L));
    }
}

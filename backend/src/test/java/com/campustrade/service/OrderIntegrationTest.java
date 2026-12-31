package com.campustrade.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.concurrent.*;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;

@AutoConfigureMockMvc
@SpringBootTest(properties={
    "spring.datasource.url=jdbc:h2:mem:market;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=TRANSACTION,USER;LOCK_TIMEOUT=10000",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.password=",
    "jwt.secret=isolated-test-only-secret-not-for-use","MARKET_REDIS_URL=${test.redis.url:}",
    "spring.sql.init.mode=never","orders.scheduling.enabled=false","RESERVATION_TIMEOUT_MINUTES=1440"
})
class OrderIntegrationTest {
    @Autowired MockMvc http;
    @Autowired TransactionService orders;
    @Autowired ProductService products;
    @Autowired JdbcTemplate db;
    @Autowired com.campustrade.mapper.ProductMapper mapper;

    @Autowired com.campustrade.mapper.TransactionMapper transactions;

    private void expireNow(Long id) {
        db.update("UPDATE `transaction` SET reservation_deadline=UNIX_TIMESTAMP() WHERE id=?",id);
    }

    @Test void schedulerPicksUpOverdueOrdersOnStartup() {
        Long id = orders.create(2L,1L);
        expireNow(id);
        try (var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.registerBean(OrderExpiryJob.class, () -> new OrderExpiryJob(transactions,orders));
            context.refresh();
            org.awaitility.Awaitility.await().atMost(5,TimeUnit.SECONDS)
                    .until(() -> "TIMEOUT".equals(transactions.selectById(id).getCancelReason()));
        }
        assertEquals("SELLING",db.queryForObject("SELECT status FROM product WHERE id=1",String.class));
    }

    @Test void scheduledCancellationReleasesOnlyOnce() {
        Long id = orders.create(2L,1L);
        var job = new OrderExpiryJob(transactions,orders);
        var row = orders.getMyTransactions(2L,1,10).getRecords().get(0);
        assertTrue(row.getReservationDeadline()-row.getServerTime() >= 86398);
        job.sweep();
        assertEquals("PENDING",transactions.selectById(id).getStatus());
        expireNow(id);
        job.sweep();
        assertEquals("CANCELLED",transactions.selectById(id).getStatus());
        assertEquals("TIMEOUT",transactions.selectById(id).getCancelReason());
        Long next = orders.create(3L,1L);
        assertFalse(orders.cancelExpired(id));
        job.sweep();
        assertEquals("PENDING",transactions.selectById(next).getStatus());
        assertThrows(IllegalStateException.class,()->orders.create(4L,1L));
    }

    @Test void lateAcceptanceCommitsCancellationBeforeNextSweep() {
        Long id = orders.create(2L,1L);
        expireNow(id);
        assertThrows(com.campustrade.service.impl.TransactionServiceImpl.ReservationExpired.class,
                ()->accept(id));
        assertEquals("TIMEOUT",transactions.selectById(id).getCancelReason());
        assertNotNull(orders.create(3L,1L));
    }

    @Autowired com.campustrade.common.JwtUtil jwt;

    @Test void moderationSurvivesExpiryAndCannotBeUndoneBySeller() {
        Long id = orders.create(2L,1L);
        products.moderateStatus(1L,"BLOCKED");
        assertThrows(IllegalStateException.class, () -> products.moderateStatus(1L,"UNBLOCK"));
        expireNow(id);
        assertTrue(orders.cancelExpired(id));
        assertEquals("BLOCKED", db.queryForObject("SELECT status FROM product WHERE id=1",String.class));
        assertThrows(IllegalStateException.class, () -> products.updateStatus(1L,1L,"SELLING"));
        assertThrows(IllegalStateException.class, () -> products.getDetail(1L,null));
        products.moderateStatus(1L,"UNBLOCK");
        assertEquals("TAKEN_DOWN", db.queryForObject("SELECT status FROM product WHERE id=1",String.class));
        products.updateStatus(1L,1L,"SELLING");
    }

    @Test void blockedListingStaysBlockedAfterCancellationOrCompletion() {
        Long id = orders.create(2L,1L);
        products.moderateStatus(1L,"BLOCKED");
        orders.updateStatus(2L,id,"CANCELLED");
        assertEquals("BLOCKED",db.queryForObject("SELECT status FROM product WHERE id=1",String.class));
        products.moderateStatus(1L,"UNBLOCK");
        products.updateStatus(1L,1L,"SELLING");
        id = orders.create(2L,1L);
        accept(id);
        products.moderateStatus(1L,"BLOCKED");
        orders.updateStatus(1L,id,"RECEIVED");
        orders.updateStatus(2L,id,"COMPLETED");
        assertEquals("COMPLETED",transactions.selectById(id).getStatus());
        assertEquals("BLOCKED",db.queryForObject("SELECT status FROM product WHERE id=1",String.class));
    }

    @Test void reportDecisionIsFinalAndOnlyConfirmedReportsBlockProducts() throws Exception {
        db.execute("CREATE TABLE report(id BIGINT PRIMARY KEY,user_id BIGINT,product_id BIGINT,reason VARCHAR,description VARCHAR,status VARCHAR,create_time TIMESTAMP,update_time TIMESTAMP)");
        db.update("INSERT INTO report(id,product_id,status) VALUES (1,1,'PENDING'), (2,1,'PENDING')");
        String admin="Bearer "+jwt.generateToken(5L,"ADMIN");
        http.perform(put("/api/admin/reports/1/status").param("status","DISMISSED").header("Authorization",admin))
                .andExpect(jsonPath("$.code").value(200));
        assertEquals("SELLING",db.queryForObject("SELECT status FROM product WHERE id=1",String.class));
        http.perform(put("/api/admin/reports/2/status").param("status","RESOLVED").header("Authorization",admin))
                .andExpect(jsonPath("$.code").value(200));
        assertEquals("BLOCKED",db.queryForObject("SELECT status FROM product WHERE id=1",String.class));
        http.perform(put("/api/admin/reports/2/status").param("status","DISMISSED").header("Authorization",admin))
                .andExpect(jsonPath("$.code").value(409));
    }

    @Test void reservationContactAndReminders() throws Exception {
        db.execute("""
            CREATE TABLE IF NOT EXISTS conversation(id BIGINT AUTO_INCREMENT PRIMARY KEY, buyer_id BIGINT,
            seller_id BIGINT,product_id BIGINT,last_message VARCHAR,last_time TIMESTAMP,buyer_unread INT,
            seller_unread INT,create_time TIMESTAMP,update_time TIMESTAMP)
            """);
        Long id=orders.create(2L,1L);
        String seller="Bearer "+jwt.generateToken(1L,"USER");
        String other="Bearer "+jwt.generateToken(3L,"USER");
        String admin="Bearer "+jwt.generateToken(5L,"ADMIN");
        String request="{\"transactionId\":"+id+"}";
        http.perform(post("/api/chat/conversation").header("Authorization",other).contentType("application/json").content(request))
                .andExpect(jsonPath("$.code").value(403));
        http.perform(post("/api/chat/conversation").header("Authorization",seller).contentType("application/json").content(request))
                .andExpect(jsonPath("$.data.buyerId").value(2)).andExpect(jsonPath("$.data.sellerId").value(1));
        assertEquals(1,transactions.reminders(1L));
        http.perform(put("/api/transaction/"+id+"/status").param("status","ACCEPTED").header("Authorization",seller)
                .contentType("application/json").content("{\"meetupAt\":"+(transactions.nowSeconds()+3600)+",\"meetupPlace\":\"Library\"}"))
                .andExpect(jsonPath("$.code").value(200));
        assertEquals(0,transactions.reminders(1L));
        db.update("UPDATE `transaction` SET meetup_at=UNIX_TIMESTAMP()-1 WHERE id=?",id);
        assertEquals(1,transactions.reminders(1L));
        assertEquals(1,transactions.reminders(2L));
        http.perform(get("/api/admin/transactions").header("Authorization",admin))
                .andExpect(jsonPath("$.data.records[0].status").value("ACCEPTED"));
        assertEquals("ACCEPTED",transactions.selectById(id).getStatus());
        orders.updateStatus(1L,id,"RECEIVED");
        assertEquals(0,transactions.reminders(1L));
        assertEquals(1,transactions.reminders(2L));
    }

    private void accept(Long id) {
        orders.updateStatus(1L,id,"ACCEPTED",transactions.nowSeconds()+3600,"前湖校区 · 图书馆");
    }

    @Test void onlySellerAcceptsAndOnlyBuyerCompletes() {
        Long id = orders.create(2L,1L);
        assertThrows(IllegalStateException.class,()->orders.updateStatus(2L,id,"ACCEPTED"));
        assertThrows(IllegalArgumentException.class,()->orders.updateStatus(1L,id,"ACCEPTED",1L,"图书馆"));
        assertThrows(IllegalArgumentException.class,()->orders.updateStatus(1L,id,"ACCEPTED",transactions.nowSeconds()+60,"  "));
        assertThrows(IllegalStateException.class,()->orders.updateStatus(2L,id,"PAID"));
        accept(id);
        assertEquals("前湖校区 · 图书馆", transactions.selectById(id).getMeetupPlace());
        expireNow(id);
        assertFalse(orders.cancelExpired(id));
        assertThrows(IllegalStateException.class,()->orders.updateStatus(2L,id,"RECEIVED"));
        assertThrows(IllegalStateException.class,()->orders.updateStatus(2L,id,"COMPLETED"));
        orders.updateStatus(1L,id,"RECEIVED");
        assertThrows(IllegalStateException.class,()->orders.updateStatus(1L,id,"COMPLETED"));
        orders.updateStatus(2L,id,"COMPLETED");
        assertEquals("SOLD",db.queryForObject("SELECT status FROM product WHERE id=1",String.class));
    }

    @Test void bothSidesCanCancelBeforeReceipt() {
        for(long userId : new long[]{1,2}) {
            Long id=orders.create(2L,1L);
            accept(id);
            orders.updateStatus(userId,id,"CANCELLED");
            assertEquals("MANUAL",transactions.selectById(id).getCancelReason());
            assertEquals("SELLING",db.queryForObject("SELECT status FROM product WHERE id=1",String.class));
        }
    }

    @Test void legacyPaymentCannotExpireOrBeCancelled() {
        Long id=orders.create(2L,1L);
        db.update("UPDATE `transaction` SET status='PAID',reservation_deadline=1 WHERE id=?",id);
        assertFalse(orders.cancelExpired(id));
        assertThrows(IllegalStateException.class,()->orders.updateStatus(2L,id,"CANCELLED"));
        orders.updateStatus(1L,id,"RECEIVED");
        orders.updateStatus(2L,id,"COMPLETED");
    }

    @Test void paidOrdersAreProtected() {
        Long id = orders.create(2L,1L);
        accept(id);
        orders.updateStatus(1L,id,"RECEIVED");
        expireNow(id);
        new OrderExpiryJob(transactions,orders).sweep();
        assertFalse(orders.cancelExpired(id));
        assertEquals("RECEIVED",transactions.selectById(id).getStatus());
        orders.updateStatus(2L,id,"COMPLETED");
    }

    @Test void failedReleaseRollsBackCancellation() {
        Long id = orders.create(2L,1L);
        expireNow(id);
        db.update("UPDATE product SET status='TAKEN_DOWN'");
        assertThrows(IllegalStateException.class,()->orders.cancelExpired(id));
        assertEquals("PENDING",transactions.selectById(id).getStatus());
        db.update("UPDATE product SET status='RESERVED'");
        assertTrue(orders.cancelExpired(id));
    }

    @Test void concurrentSweepersOnlyOneWins() throws Exception {
        Long id = orders.create(2L,1L);
        expireNow(id);
        var workers = Executors.newFixedThreadPool(2);
        try {
            var a = workers.submit(()->orders.cancelExpired(id));
            var b = workers.submit(()->orders.cancelExpired(id));
            assertNotEquals(a.get(10,TimeUnit.SECONDS), b.get(10,TimeUnit.SECONDS));
            assertEquals("TIMEOUT",transactions.selectById(id).getCancelReason());
        } finally { workers.shutdownNow(); }
    }

    @Test void completedSamplesUseSnapshot() {
        db.execute("CREATE TABLE IF NOT EXISTS category(id BIGINT PRIMARY KEY, name VARCHAR)");
        db.update("INSERT INTO category VALUES (7,'数码')");
        db.update("UPDATE product SET category_id=7,title='NCU-Pro',`condition`='全新'");
        Long id = orders.create(2L,1L);
        accept(id);
        orders.updateStatus(1L,id,"RECEIVED");
        orders.updateStatus(2L,id,"COMPLETED");
        db.update("UPDATE product SET title='其他',price=1");
        var samples = new PriceSamples(mapper, new com.fasterxml.jackson.databind.ObjectMapper(), "");
        var result = samples.collect("NCU pro","数码","全新",null);
        assertEquals("[189.00]", String.valueOf(result.get("completed")));
        assertEquals("[]", String.valueOf(samples.collect("NCU pro","数码","全新",1L).get("completed")));
    }

    @Test void sellerRatingsKeepOneDetailPerTransaction() throws Exception {
        db.execute("CREATE TABLE rating(transaction_id BIGINT UNIQUE, seller_id BIGINT, score INT, content VARCHAR)");
        String auth = "Bearer " + jwt.generateToken(2L,"USER");
        http.perform(get("/api/rating/seller/1").header("Authorization",auth))
                .andExpect(jsonPath("$.data.count").value(0)).andExpect(jsonPath("$.data.avgScore").value(0.0));
        db.update("INSERT INTO `transaction`(id,product_id,status) VALUES (10,1,'COMPLETED'),(11,1,'COMPLETED')");
        db.update("INSERT INTO rating VALUES (10,1,4,'good'),(11,1,5,'great'),(12,2,1,'other')");
        http.perform(get("/api/rating/seller/1").header("Authorization",auth))
                .andExpect(jsonPath("$.data.count").value(2))
                .andExpect(jsonPath("$.data.avgScore").value(4.5))
                .andExpect(jsonPath("$.data.detailRatings.length()").value(2))
                .andExpect(jsonPath("$.data.detailRatings[0].productId").value(1))
                .andExpect(jsonPath("$.data.detailRatings[0].count").value(1));
    }

    @Test void marketPriceRejectsOutliers() {
        var result = new java.util.HashMap<String,Object>();
        MarketEstimate.apply(result, java.util.Map.of("campus", java.util.List.of(90,100,110,20000)));
        assertEquals(100.0,result.get("suggestedPrice"));
    }

    private void createUsers() {
        db.execute("DROP TABLE IF EXISTS `user`");
        db.execute("""
            CREATE TABLE `user`(id BIGINT AUTO_INCREMENT PRIMARY KEY, username VARCHAR UNIQUE,
            password VARCHAR, nickname VARCHAR, email VARCHAR_IGNORECASE UNIQUE, phone VARCHAR UNIQUE, avatar VARCHAR,
            role VARCHAR, status INT, create_time TIMESTAMP, update_time TIMESTAMP)
            """);
    }

    @Test void contactsAreUniqueAndOptionalEmailCanBeCleared() throws Exception {
        createUsers();
        db.update("INSERT INTO `user`(id,username,phone,email) VALUES (1,'u_13800000001','13800000001','a@example.com'), (2,'student','13800000002',NULL)");
        String auth = "Bearer " + jwt.generateToken(2L,"USER");
        for (String body : java.util.List.of(
                """
                {"phone":"13800000001","password":"demo123"}
                """,
                """
                {"phone":"13800000003","email":" A@Example.com ","password":"demo123"}
                """)) {
            http.perform(post("/api/user/register").contentType("application/json").content(body))
                    .andExpect(jsonPath("$.code").value(409));
            http.perform(put("/api/user/profile").header("Authorization",auth).contentType("application/json").content(body))
                    .andExpect(jsonPath("$.code").value(409));
        }
        http.perform(put("/api/user/profile").header("Authorization",auth).contentType("application/json").content("""
                {"phone":"13800000002","email":" B@example.com "}
                """)).andExpect(jsonPath("$.code").value(200));
        assertEquals("b@example.com",db.queryForObject("SELECT email FROM `user` WHERE id=2",String.class));
        http.perform(put("/api/user/profile").header("Authorization",auth).contentType("application/json").content("""
                {"email":"   "}
                """)).andExpect(jsonPath("$.code").value(200));
        assertNull(db.queryForObject("SELECT email FROM `user` WHERE id=2",String.class));
        db.update("INSERT INTO `user`(username) VALUES ('admin')");
        assertThrows(org.springframework.dao.DuplicateKeyException.class, () ->
                db.update("UPDATE `user` SET phone='13800000001' WHERE id=2"));
        assertThrows(org.springframework.dao.DuplicateKeyException.class, () ->
                db.update("UPDATE `user` SET email='A@example.com' WHERE id=2"));
    }

    @Test void changingPhoneReleasesOldNumberDespiteGeneratedUsername() throws Exception {
        createUsers();
        db.update("INSERT INTO `user`(id,username,phone) VALUES (1,'u_13800000001','13800000001')");
        String auth = "Bearer " + jwt.generateToken(1L,"USER");
        http.perform(put("/api/user/profile").header("Authorization",auth).contentType("application/json").content("""
                {"phone":"13800000002"}
                """)).andExpect(jsonPath("$.code").value(200));
        http.perform(post("/api/user/register").contentType("application/json").content("""
                {"phone":"13800000001","password":"demo123"}
                """)).andExpect(jsonPath("$.code").value(200));
        assertNotEquals(1L,db.queryForObject("SELECT id FROM `user` WHERE phone='13800000001'",Long.class));
    }

    @Test void registerAndLoginWithoutBinding() throws Exception {
        createUsers();
        db.update("DELETE FROM campus_email_binding");
        http.perform(post("/api/user/register").contentType("application/json").content("""
                {"phone":"13800000999","password":"demo123"}
                """)).andExpect(jsonPath("$.code").value(200));
        var login = http.perform(post("/api/user/login").contentType("application/json").content("""
                {"account":"13800000999","password":"demo123"}
                """)).andExpect(jsonPath("$.data.userInfo.campusVerified").value(false)).andReturn();
        var data = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(login.getResponse().getContentAsByteArray()).path("data");
        String auth = "Bearer " + data.path("token").asText();
        long id = data.path("userInfo").path("id").asLong();
        http.perform(put("/api/user/profile").header("Authorization",auth).contentType("application/json").content("""
                {"email":"contact@ncu.edu.cn","campusVerified":true}
                """)).andExpect(jsonPath("$.code").value(200));
        http.perform(get("/api/user/profile").header("Authorization",auth))
                .andExpect(jsonPath("$.data.campusVerified").value(false));
        http.perform(post("/api/transaction/create").param("productId","1").header("Authorization",auth))
                .andExpect(jsonPath("$.code").value(403));
        String listing = """
                {"title":"耳机","categoryId":1,"price":100}
                """;
        http.perform(post("/api/product/publish").header("Authorization",auth)
                .contentType("application/json").content(listing)).andExpect(jsonPath("$.code").value(403));
        db.update("INSERT INTO campus_email_binding VALUES (?,?)",id,"real@ncu.edu.cn");
        http.perform(get("/api/user/profile/public").param("id",Long.toString(id)))
                .andExpect(jsonPath("$.data.campusVerified").value(true))
                .andExpect(jsonPath("$.data.email").doesNotExist());
        http.perform(post("/api/product/publish").header("Authorization",auth)
                .contentType("application/json").content(listing)).andExpect(jsonPath("$.code").value(200));
    }

    @Test void verificationRequiredBeforeListingAndPurchase() {
        assertThrows(CampusEmail.Failure.class, () -> orders.create(99L,1L));
        assertThrows(CampusEmail.Failure.class, () -> products.publish(99L,new com.campustrade.dto.ProductPublishDto()));
        db.update("DELETE FROM campus_email_binding WHERE user_id=1");
        assertThrows(CampusEmail.Failure.class, () -> products.updateStatus(1L,1L,"SELLING"));
        assertEquals("SELLING",db.queryForObject("SELECT status FROM product WHERE id=1",String.class));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM `transaction`",Integer.class));
    }

    @BeforeEach void setup() {
        db.execute("DROP TABLE IF EXISTS campus_email_binding");
        db.execute("CREATE TABLE campus_email_binding(user_id BIGINT PRIMARY KEY,email VARCHAR(100) UNIQUE)");
        for (int i=1;i<=25;i++) db.update("INSERT INTO campus_email_binding VALUES (?,?)",i,i+"@ncu.edu.cn");
        db.execute("DROP TABLE IF EXISTS `transaction`");
        db.execute("DROP TABLE IF EXISTS product");
        db.execute("""
            CREATE TABLE product(id BIGINT AUTO_INCREMENT PRIMARY KEY,user_id BIGINT,category_id BIGINT,title VARCHAR(200),
            description VARCHAR, price DECIMAL(10,2),original_price DECIMAL(10,2),`condition` VARCHAR,
            images VARCHAR,status VARCHAR,view_count INT,create_time TIMESTAMP,update_time TIMESTAMP)
            """);
        db.execute("""
            CREATE TABLE `transaction`(id BIGINT AUTO_INCREMENT PRIMARY KEY,product_id BIGINT,
            seller_id BIGINT,buyer_id BIGINT,status VARCHAR,create_time TIMESTAMP, update_time TIMESTAMP,
            reservation_deadline BIGINT,cancel_reason VARCHAR,meetup_at BIGINT,meetup_place VARCHAR,
            product_price DECIMAL(10,2),product_title VARCHAR,product_images VARCHAR,product_condition VARCHAR,
            product_category_id BIGINT, active_product_id BIGINT GENERATED ALWAYS AS
            (CASE WHEN status IN ('PENDING','ACCEPTED','RECEIVED','PAID') THEN product_id ELSE NULL END) UNIQUE)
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
        assertThrows(IllegalStateException.class,()->orders.updateStatus(1L,id,"PAID"));
        assertThrows(IllegalArgumentException.class,()->orders.updateStatus(5L,id,"CANCELLED"));
        accept(id);
        orders.updateStatus(1L,id,"RECEIVED");
        assertThrows(IllegalStateException.class,()->orders.updateStatus(2L,id,"CANCELLED"));
        orders.updateStatus(2L,id,"COMPLETED");
        db.update("UPDATE product SET price=1");
        assertEquals(189,orders.getMyTransactions(1L,1,10).getRecords().get(0).getProductPrice().intValue());
    }

    @Test void staleCancellationCannotUnlockNextSale() {
        Long id=orders.create(2L,1L);
        orders.updateStatus(1L,id,"CANCELLED");
        assertEquals("REJECTED",transactions.selectById(id).getCancelReason());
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

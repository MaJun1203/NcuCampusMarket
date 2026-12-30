package com.campustrade.service;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import static org.junit.jupiter.api.Assertions.*;

class CampusEmailTest {
    @Test void onlyExactDomain() {
        assertEquals("abc.12@ncu.edu.cn",CampusEmail.normalize(" ABC.12@NCU.EDU.CN "));
        for (String value : new String[]{"me@sub.ncu.edu.cn","a@ncu.edu.cn.example","x@xxncu.edu.cn",
                "a@x@ncu.edu.cn","a..b@ncu.edu.cn","user+1@ncu.edu.cn","x\r\ncc:y@ncu.edu.cn","@ncu.edu.cn"})
            assertThrows(CampusEmail.Failure.class,()->CampusEmail.normalize(value));
    }

    static class Inbox extends JavaMailSenderImpl {
        String code;
        @Override public void send(SimpleMailMessage message) {
            var match = java.util.regex.Pattern.compile("[0-9]{6}").matcher(message.getText());
            assertTrue(match.find());
            code = match.group();
        }
    }

    @Test @EnabledIfSystemProperty(named="test.redis.live",matches="true")
    void bindOnlyAfterProofAndPreventReplay() {
        var db = new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:binding;DB_CLOSE_DELAY=-1"));
        db.execute("CREATE TABLE campus_email_binding(user_id BIGINT PRIMARY KEY,email VARCHAR(100) UNIQUE)");
        var beans = new DefaultListableBeanFactory();
        var inbox = new Inbox();
        beans.registerSingleton("inbox", inbox);
        String url = System.getProperty("test.redis.url");
        var service = new CampusEmail(db, beans.getBeanProvider(JavaMailSender.class),"test@example.com",url);
        String email = "first@ncu.edu.cn";
        try (var redis = new redis.clients.jedis.JedisPooled(java.net.URI.create(url))) {
            service.send(101L,email,"localhost");
            assertFalse(service.verified(101L));
            assertEquals(429,assertThrows(CampusEmail.Failure.class,()->service.send(101L,email,"localhost")).code);
            assertThrows(CampusEmail.Failure.class,()->service.bind(102L,email,inbox.code));
            assertThrows(CampusEmail.Failure.class,()->service.bind(101L,"other@ncu.edu.cn",inbox.code));
            service.bind(101L,email,inbox.code);
            assertTrue(service.verified(101L));
            assertThrows(CampusEmail.Failure.class,()->service.bind(101L,email,inbox.code));
            redis.del("ncu:campus:email:" + cn.hutool.crypto.digest.DigestUtil.sha256Hex(email));
            service.send(102L,email,"localhost");
            assertEquals(409,assertThrows(CampusEmail.Failure.class,()->service.bind(102L,email,inbox.code)).code);
            assertFalse(service.verified(102L));
            String other="third@ncu.edu.cn";
            service.send(103L,other,"localhost");
            assertTrue(redis.ttl("ncu:campus:code:103") <= 300);
            String wrong = inbox.code.equals("000000") ? "111111" : "000000";
            for(int i=0;i<5;i++) assertThrows(CampusEmail.Failure.class,()->service.bind(103L,other,wrong));
            assertThrows(CampusEmail.Failure.class,()->service.bind(103L,other,inbox.code));
        } finally { service.close(); }
    }
}

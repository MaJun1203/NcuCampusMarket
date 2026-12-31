package com.campustrade.service;

import jakarta.annotation.PreDestroy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import redis.clients.jedis.JedisPooled;
import redis.clients.jedis.exceptions.JedisException;

@Service
public class CampusEmail {
    public static final class Failure extends RuntimeException {
        public final int code;
        Failure(int code, String message) { super(message); this.code = code; }
    }

    private static final Pattern EMAIL = Pattern.compile("[a-z0-9_-]+(?:[.][a-z0-9_-]+)*@ncu[.]edu[.]cn");
    private static final SecureRandom RANDOM = new SecureRandom();
    private final JdbcTemplate db;
    private final JedisPooled redis;
    private final JavaMailSender mail;
    private final String sender;

    // One outstanding challenge per account. Reserve all limits in a single Redis operation.
    private static final String ISSUE = """
        if redis.call('exists',KEYS[2],KEYS[3]) > 0 then return 0 end
        for i=4,6 do
          local max = i == 6 and 100 or 10
          if tonumber(redis.call('get',KEYS[i]) or '0') >= max then return -1 end
        end
        for i=4,6 do
          if redis.call('incr',KEYS[i]) == 1 then redis.call('expire',KEYS[i],86400) end
        end
        for i=2,3 do redis.call('set',KEYS[i],'1','EX',60) end
        redis.call('hset',KEYS[1],'proof',ARGV[1],'left',5)
        redis.call('expire',KEYS[1],300)
        return 1
        """;
    private static final String CHECK = """
        local proof = redis.call('hget',KEYS[1],'proof')
        if not proof then return -1 end
        if proof == ARGV[1] then redis.call('del',KEYS[1]); return 1 end
        if redis.call('hincrby',KEYS[1],'left',-1) <= 0 then
          redis.call('del',KEYS[1]); return -1
        end
        return 0
        """;

    public CampusEmail(JdbcTemplate db, ObjectProvider<JavaMailSender> provider,
                       @Value("${CAMPUS_MAIL_FROM:${spring.mail.username:}}") String sender,
                       @Value("${MARKET_REDIS_URL:}") String url) {
        this.db = db;
        this.mail = provider.getIfAvailable();
        this.sender = sender;
        redis = url.isBlank() ? null : new JedisPooled(URI.create(url), 800);
    }

    static String normalize(String input) {
        String email = input == null ? "" : input.trim().toLowerCase(Locale.ROOT);
        if (email.length() > 75 || !EMAIL.matcher(email).matches())
            throw new Failure(400, "请输入有效的 @ncu.edu.cn 校园邮箱");
        return email;
    }

    public boolean verified(Long userId) {
        return db.queryForObject("SELECT COUNT(*) FROM campus_email_binding WHERE user_id=?", Integer.class, userId) > 0;
    }

    public void requireVerified(Long userId) {
        if (!verified(userId)) throw new Failure(403, "请先验证并绑定校园邮箱");
    }

    static String digest(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("当前 Java 环境缺少 SHA-256", e);
        }
    }

    private long run(String script, List<String> keys, String proof) {
        if (redis == null) throw new Failure(503, "校园邮箱验证服务尚未配置");
        try {
            return (long)redis.eval(script, keys, List.of(proof));
        } catch (JedisException e) {
            throw new Failure(503, "验证服务暂不可用，请稍后重试");
        }
    }

    private static String challenge(Long id) { return "ncu:campus:code:" + id; }

    public void send(Long id, String input, String ip) {
        String email = normalize(input);
        if (verified(id)) throw new Failure(409,"当前账号已绑定校园邮箱");
        if (mail == null || sender.isBlank()) throw new Failure(503,"校园邮件发送服务尚未配置");
        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        String user = "ncu:campus:user:" + id;
        String address = "ncu:campus:email:" + digest(email);
        String proof = digest(id + ":" + email + ":" + code);
        long state = run(ISSUE, List.of(challenge(id), user, address, user + ":day",
                address + ":day", "ncu:campus:ip:" + digest(ip)), proof);
        if (state == 0) throw new Failure(429,"请在上次发送 60 秒后重试");
        if (state < 0) throw new Failure(429,"发送次数已达上限，请稍后再试");
        var message = new SimpleMailMessage();
        message.setFrom(sender);
        message.setTo(email);
        message.setSubject("Ncu校集 · 绑定校园邮箱");
        message.setText("你的校园邮箱绑定验证码为 " + code + "，5 分钟内有效。请勿转发验证码。如非本人操作，请忽略本邮件。");
        try {
            mail.send(message);
        } catch (MailException e) {
            run("if redis.call('hget',KEYS[1],'proof') == ARGV[1] then redis.call('del',KEYS[1]) end return 0",
                    List.of(challenge(id)), proof);
            throw new Failure(503,"验证码发送失败，请稍后重试");
        }
    }

    public void bind(Long id, String input, String code) {
        String email = normalize(input);
        if (code == null || !code.matches("[0-9]{6}")) throw new Failure(400,"请输入六位验证码");
        long result = run(CHECK, List.of(challenge(id)), digest(id + ":" + email + ":" + code));
        if (result < 0) throw new Failure(400,"验证码已失效，请重新获取");
        if (result == 0) throw new Failure(400,"邮箱或验证码不正确");
        try {
            db.update("INSERT INTO campus_email_binding (user_id,email) VALUES (?,?)", id, email);
        } catch (DuplicateKeyException e) {
            throw new Failure(409,"该账号或校园邮箱已经绑定");
        }
    }

    @PreDestroy public void close() { if (redis != null) redis.close(); }
}

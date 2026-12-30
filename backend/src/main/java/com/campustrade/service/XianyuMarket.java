package com.campustrade.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import redis.clients.jedis.JedisPooled;
import redis.clients.jedis.params.SetParams;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Pattern;

@Service
public class XianyuMarket {
    public record Listing(String id, String title, BigDecimal price, String image, String url) {}
    public record Report(List<Listing> items, BigDecimal mean, BigDecimal median, long observedAt, String notice) {}
    private static final Pattern NOISE = Pattern.compile("求购|回收|求租|出租|租赁|日租|定金|订金|维修服务|仅配件|仅包装|空盒|仅机盒|配件专拍|分期首付|保护壳|保护套|钢化膜");
    private static final int TTL = 1800;
    private static final String RESERVE = """
        if redis.call('exists',KEYS[1])==1 then return 0 end
        if tonumber(redis.call('get',KEYS[2]) or '0') >= tonumber(ARGV[1]) then return -1 end
        redis.call('set',KEYS[1],'1','EX',30)
        redis.call('incr',KEYS[2])
        redis.call('expire',KEYS[2],172800)
        return 1
        """;
    private final ObjectMapper json;
    private final JedisPooled redis;
    private final int limit;
    private final Path quotaDir;
    private final Map<String, Report> local = new ConcurrentHashMap<>();
    private final Set<String> pending = ConcurrentHashMap.newKeySet();
    private final Function<String, JsonNode> provider;

    @Autowired
    public XianyuMarket(ObjectMapper json, @Value("${DATAXAPI_API_KEY:}") String key,
                        @Value("${DATAXAPI_DAILY_LIMIT:10}") int limit, @Value("${MARKET_REDIS_URL:}") String redisUrl) {
        this(json, limit, redisUrl, Path.of(System.getProperty("user.home"), ".ncu-market"),
             client(json, key.isBlank() ? localKey() : key.strip()));
    }

    XianyuMarket(ObjectMapper json, int limit, String redisUrl, Path quotaDir, Function<String,JsonNode> provider) {
        this.json = json;
        this.limit = limit;
        this.quotaDir = quotaDir;
        this.provider = provider;
        redis = redisUrl.isBlank() ? null : new JedisPooled(URI.create(redisUrl), 500);
    }

    private static String localKey() {
        for (String file : List.of("backend/.env", ".env")) {
            Path path = Path.of(file);
            if (!Files.isRegularFile(path)) continue;
            try (var lines = Files.lines(path)) {
                var key = lines.map(String::strip).filter(s -> s.startsWith("DATAXAPI_API_KEY="))
                        .map(s -> s.substring(s.indexOf('=') + 1).strip().replaceAll("^[\"']|[\"']$", ""))
                        .findFirst();
                if (key.isPresent()) return key.get();
            } catch (IOException ignored) { return ""; }
        }
        return "";
    }

    private static Function<String,JsonNode> client(ObjectMapper json, String key) {
        if (key.isBlank()) return null;
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        return query -> {
            var url = "https://api.dataxapi.com/v1/xianyu/products/search?query=" +
                    URLEncoder.encode(query, StandardCharsets.UTF_8);
            var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(12))
                    .header("Authorization", "Bearer " + key).GET().build();
            try {
                var response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
                if (response.statusCode() == 200) return json.readTree(response.body());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (IOException ignored) { }
            throw new IllegalStateException();
        };
    }

    private static Report unavailable(String message) {
        return new Report(List.of(), null, null, 0, message);
    }

    private synchronized boolean reserveLocal(String day) throws IOException {
        Files.createDirectories(quotaDir);
        try (var channel = FileChannel.open(quotaDir.resolve(day + ".calls"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.lock()) {
            if (channel.size() >= limit) return false;
            channel.write(java.nio.ByteBuffer.wrap(new byte[]{1}), channel.size());
            channel.force(true);
            return true;
        }
    }

    public Report search(String input) {
        String query = input.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        if (query.length() < 2 || query.length() > 80) return unavailable("请填写 2 至 80 字的商品型号");
        if (provider == null || limit <= 0) return unavailable("暂未开启闲鱼查询，原有估价仍可使用");
        String key = "ncu:xianyu:v1:" + UUID.nameUUIDFromBytes(query.getBytes(StandardCharsets.UTF_8));
        String day = LocalDate.now(ZoneId.of("Asia/Shanghai")).toString();
        String busy = "同款正在查询，请稍后再试";
        if (!pending.add(key)) return unavailable(busy);
        try {
            if (redis != null) {
                String cached = redis.get(key);
                if (cached != null) return json.readValue(cached, Report.class);
                long result = (long) redis.eval(RESERVE, List.of(key + ":busy", "ncu:xianyu:quota:" + day),
                        List.of(Integer.toString(limit)));
                if (result == 0) return unavailable(busy);
                if (result < 0) return unavailable("今日闲鱼查询额度已用完");
            } else {
                local.values().removeIf(r -> r.observedAt + TTL * 1000L <= System.currentTimeMillis());
                Report cached = local.get(key);
                if (cached != null) return cached;
                if (!reserveLocal(day)) return unavailable("今日闲鱼查询额度已用完");
            }
            var report = parse(provider.apply(query), query);
            if (redis == null) local.put(key, report);
            else redis.set(key, json.writeValueAsString(report), SetParams.setParams().ex(TTL));
            return report;
        } catch (Exception ignored) {
            return unavailable("闲鱼行情暂不可用，原有估价仍可使用");
        } finally {
            pending.remove(key);
        }
    }

    static Report parse(JsonNode response, String query) {
        JsonNode rows = response.path("data").path("items");
        if (!"ok".equals(response.path("code").asText()) || !rows.isArray()) throw new IllegalStateException();
        var seen = new HashSet<String>();
        List<Listing> items = new ArrayList<>();
        for (var row : rows) {
            String id = row.path("id").asText("");
            String title = row.path("title").asText("").strip();
            String amount = row.path("price").asText("");
            if (!id.matches("[0-9]{5,25}") || title.isEmpty() || !amount.matches("[0-9]{1,8}(\\.[0-9]{1,2})?")
                    || !"CNY".equals(row.path("currency").asText("CNY"))) continue;
            var noise = NOISE.matcher(title);
            boolean excluded = false;
            while (noise.find()) if (!query.contains(noise.group())) { excluded = true; break; }
            BigDecimal price = new BigDecimal(amount);
            if (excluded || price.signum() <= 0 || !seen.add(id)) continue;
            String image = row.path("images").path(0).asText("");
            if (!image.matches("https://[a-zA-Z0-9.-]+\\.alicdn\\.com/.*")) image = "";
            items.add(new Listing(id, title, price, image, "https://www.goofish.com/item?id=" + id));
            if (items.size() == 20) break;
        }
        items.sort(Comparator.comparing(Listing::price));
        if (items.size() >= 3) {
            double center = median(items).doubleValue();
            items.removeIf(i -> i.price.doubleValue() < center * .4 || i.price.doubleValue() > center * 2);
        }
        if (items.isEmpty()) return new Report(List.of(), null, null, System.currentTimeMillis(), "暂无匹配的在售商品");
        var mean = items.stream().map(Listing::price).reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(items.size()), 2, RoundingMode.HALF_UP);
        return new Report(items, mean, median(items), System.currentTimeMillis(), null);
    }

    private static BigDecimal median(List<Listing> sorted) {
        int size = sorted.size();
        return sorted.get((size-1)/2).price.add(sorted.get(size/2).price)
                .divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
    }

    @PreDestroy public void close() { if (redis != null) redis.close(); }
}

package com.campustrade.service;

import com.campustrade.mapper.ProductMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;

@Service
public class PriceSamples {
    private static final Logger log = LoggerFactory.getLogger(PriceSamples.class);
    private final ProductMapper products;
    private final ObjectMapper json;
    private final String feed;

    public PriceSamples(ProductMapper products, ObjectMapper json,
                        @Value("${MARKET_QUOTES_FILE:}") String feed) {
        this.products = products;
        this.json = json;
        this.feed = feed;
    }

    // Only a server-managed, authorized export is read. No client-supplied URLs or paths.
    public record Quote(String id, String title, String category, String condition,
                        double price, String observedAt) {}

    public Map<String,Object> collect(String title, String category, String condition, Long excludeId) {
        Map<String,Object> result = new LinkedHashMap<>();
        String key = normalize(title);
        if (key.length() < 2 || key.length() > 120 || category == null || category.isBlank()
                || condition == null || condition.isBlank()) return result;
        try {
            var rows = products.priceSamples(key, category, condition, excludeId);
            result.put("campus", rows.stream().filter(r -> "SELLING".equals(r.get("state"))).map(r -> r.get("price")).toList());
            result.put("completed", rows.stream().filter(r -> "SOLD".equals(r.get("state"))).map(r -> r.get("price")).toList());
        } catch (RuntimeException e) {
            log.warn("Campus price samples unavailable", e);
            result.put("campusUnavailable", true);
        }
        if (feed.isBlank()) return result;
        try {
            result.put("external", quotes().stream()
                    .filter(q -> category.equals(q.category()) && condition.equals(q.condition())
                            && normalize(q.title()).equals(key))
                    .sorted(Comparator.comparing(Quote::observedAt).reversed().thenComparing(Quote::id))
                    .limit(200).map(Quote::price).toList());
        } catch (Exception e) {
            log.warn("Market quote import failed: {}", e.getClass().getSimpleName());
            result.put("externalUnavailable", true);
        }
        return result;
    }

    private record Stamp(java.nio.file.attribute.FileTime modified, long size, Object fileKey, LocalDate date) {}
    private Stamp cachedStamp;
    private List<Quote> cachedQuotes = List.of();

    private synchronized List<Quote> quotes() throws java.io.IOException {
        Path path = Path.of(feed);
        var attrs = Files.readAttributes(path, java.nio.file.attribute.BasicFileAttributes.class);
        LocalDate today = LocalDate.now();
        var stamp = new Stamp(attrs.lastModifiedTime(), attrs.size(), attrs.fileKey(), today);
        if (stamp.equals(cachedStamp)) return cachedQuotes;
        if (attrs.size() > 2_000_000) throw new IllegalArgumentException("Feed exceeds 2MB");
        Quote[] quotes = json.readValue(path.toFile(), Quote[].class);

        Map<String,Quote> latest = new HashMap<>();
        for (Quote q : quotes) {
            if (q == null || q.id() == null || q.id().isBlank() || q.observedAt() == null
                    || !Double.isFinite(q.price()) || q.price() <= 0) continue;
            LocalDate date;
            try { date = LocalDate.parse(q.observedAt()); }
            catch (java.time.format.DateTimeParseException ignored) { continue; }
            if (date.isAfter(today) || date.isBefore(today.minusDays(30))) continue;
            latest.merge(q.id(), q, (a,b) -> a.observedAt().compareTo(b.observedAt()) > 0 ? a : b);
        }
        cachedQuotes = List.copyOf(latest.values());
        cachedStamp = stamp;
        return cachedQuotes;
    }

    private String normalize(String title) {
        return title == null ? "" : title.replaceAll("[ _　-]+", "").toLowerCase(Locale.ROOT);
    }
}

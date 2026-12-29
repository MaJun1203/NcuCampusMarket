package com.campustrade.service;

import java.util.*;

/** Server-side market estimate uses only platform and authorized samples. */
public final class MarketEstimate {
    private MarketEstimate() {}

    public static void apply(Map<String,Object> result, Map<String,Object> samples) {
        List<Double> values = new ArrayList<>();
        for (String key : List.of("campus", "completed", "external")) {
            if (samples.get(key) instanceof List<?> rows) {
                for (Object value : rows) {
                    if (value instanceof Number n && n.doubleValue() > 0 && Double.isFinite(n.doubleValue()))
                        values.add(n.doubleValue());
                }
            }
        }
        Collections.sort(values);
        if (values.size() < 3) return;
        double center = quantile(values, .5);
        values.removeIf(p -> p < center * .4 || p > center * 2);
        if (values.size() < 3) return;
        double price = round(quantile(values, .5));
        double low = round(quantile(values, .25));
        double high = round(quantile(values, .75));
        result.put("suggestedPrice", price);
        result.put("priceRange", String.format(Locale.ROOT, "%.2f - %.2f", low, high));
        result.put("referenceNote", "同款标价中位数");
        result.put("market", Map.of("price",price, "range",List.of(low, high), "count",values.size()));
    }

    private static double quantile(List<Double> sorted, double p) {
        double pos = (sorted.size() - 1) * p;
        double lower = sorted.get((int)pos);
        return lower + (sorted.get((int)Math.ceil(pos)) - lower) * (pos - Math.floor(pos));
    }

    private static double round(double price) { return Math.round(price * 100) / 100.0; }
}

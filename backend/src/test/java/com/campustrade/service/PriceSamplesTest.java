package com.campustrade.service;

import com.campustrade.mapper.ProductMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PriceSamplesTest {
    @Test void filtersAndSeparatesSources(@TempDir Path dir) throws Exception {
        var products = mock(ProductMapper.class);
        when(products.priceSamples("airm2","数码","全新",7L)).thenReturn(List.of(
                Map.of("state","SELLING","price",3100), Map.of("state","SOLD","price",2900)));
        var json = new ObjectMapper();
        var file = dir.resolve("market.json").toFile();
        var today = LocalDate.now();
        json.writeValue(file,List.of(
            new PriceSamples.Quote("1","Air M2","数码","全新",3000,today.toString()),
            new PriceSamples.Quote("1","Air M2","数码","全新",3200,today.minusDays(2).toString()),
            new PriceSamples.Quote("2","Air M2","数码","全新",2900,today.minusDays(31).toString()),
            new PriceSamples.Quote("3","Air M2 保护壳","数码","全新",30,today.toString()),
            new PriceSamples.Quote("4","Air M2","数码","其他",500,today.toString())));
        var svc = new PriceSamples(products,json,file.toString());
        var result=svc.collect("Air M2","数码","全新",7L);
        assertEquals(List.of(3000.0),result.get("external"));
        assertEquals(List.of(3100),result.get("campus"));
        assertEquals(List.of(2900),result.get("completed"));
        assertTrue(svc.collect("","数码","全新",null).isEmpty());
        assertTrue(file.delete());
        assertEquals(true,svc.collect("Air M2","数码","全新",7L).get("externalUnavailable"));
    }
}

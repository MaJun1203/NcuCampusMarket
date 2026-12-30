package com.campustrade.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class XianyuMarketTest {
    private final ObjectMapper json = new ObjectMapper();
    @TempDir Path temp;

    @Test void filtersAndSummarizes() throws Exception {
        var result = XianyuMarket.parse(json.readTree("""
           {"code":"ok","data":{"items":[
             {"id":"10001","title":"手机","price":"120","images":["https://img.alicdn.com/a.jpg"]},
             {"id":"10002","title":"手机","price":"100","images":["https://example.com/b.jpg"]},
             {"id":"10003","title":"手机","price":"110"},
             {"id":"10004","title":"手机","price":"1"},
             {"id":"10005","title":"手机保护壳","price":"99"},
             {"id":"10003","title":"手机","price":"110"},
             {"id":"10006","title":"手机","price":"100","currency":"USD"}
           ]}}
           """), "手机");
        assertEquals(3,result.items().size());
        assertEquals(110,result.median().intValue());
        assertEquals(110,result.mean().intValue());
        assertEquals("",result.items().get(0).image());
        assertEquals("https://img.alicdn.com/a.jpg",result.items().get(2).image());
    }

    private XianyuMarket market(String url, AtomicInteger calls) {
        return new XianyuMarket(json, 1, url, temp, query -> {
            calls.incrementAndGet();
            var response = json.createObjectNode().put("code","ok");
            response.putObject("data").putArray("items").addObject()
                    .put("id","11111").put("title","耳机").put("price","199");
            return response;
        });
    }

    @Test void cacheAndPersistentLimit() {
        var calls = new AtomicInteger();
        var service = market("", calls);
        assertNull(service.search("Air Pro").notice());
        assertNull(service.search("air  pro").notice());
        assertTrue(market("", calls).search("耳机").notice().contains("额度"));
        assertEquals(1,calls.get());
    }

    @Test void failuresDoNotLeak() {
        var service = new XianyuMarket(json,1,"",temp,q -> {throw new IllegalStateException("secret");});
        assertTrue(service.search("耳机").notice().contains("暂不可用"));
        assertTrue(service.search("耳机").notice().contains("额度"));
    }

    @Test @EnabledIfSystemProperty(named="test.redis.live", matches="true")
    void sharedCacheAndLimit() {
        var calls = new AtomicInteger();
        String url = System.getProperty("test.redis.url");
        var a = market(url,calls);
        var b = market(url,calls);
        try {
            var first = a.search("耳机");
            assertNull(first.notice());
            assertEquals(first,b.search("耳机"));
            assertTrue(b.search("手机").notice().contains("额度"));
            assertEquals(1,calls.get());
        } finally { a.close(); b.close(); }
    }
}

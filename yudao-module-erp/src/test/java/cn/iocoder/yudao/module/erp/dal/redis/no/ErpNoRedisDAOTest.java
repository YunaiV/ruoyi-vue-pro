package cn.iocoder.yudao.module.erp.dal.redis.no;

import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseRedisUnitTest;
import cn.iocoder.yudao.module.erp.dal.redis.RedisKeyConstants;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

/**
 * {@link ErpNoRedisDAO} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(ErpNoRedisDAO.class)
@TestPropertySource(properties = "spring.main.allow-bean-definition-overriding=true") // 允许 Bean 覆盖，解决 BaseRedisUnitTest 里 redisTemplate 重复定义
public class ErpNoRedisDAOTest extends BaseRedisUnitTest {

    /**
     * 序号的位数
     */
    private static final int SEQUENCE_LENGTH = 6;
    /**
     * 固定的当前时间：跨月的相邻两天，用来核对单号里的日期和次日的序号重置
     */
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 3, 31, 23, 59, 59);
    private static final LocalDateTime NEXT_DAY = LocalDateTime.of(2026, 4, 1, 0, 0, 0);
    /**
     * 核对过期时间时留给生成、读取的耗时，单位：秒
     */
    private static final long EXPIRE_TOLERANCE_SECONDS = 60;

    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 本用例写入的 Redis key，用例结束后清理
     */
    private final Set<String> keys = new HashSet<>();

    @AfterEach
    public void tearDown() {
        stringRedisTemplate.delete(keys);
    }

    @Test
    public void testGenerate() {
        // 准备参数：用例专用的前缀，不和真实单据、其它用例共用序号；要写入的 key 先登记，用例结束后清理
        String prefix = randomPrefix();
        String otherPrefix = randomPrefix();
        String key = RedisKeyConstants.NO + prefix + "20260331";
        String otherKey = RedisKeyConstants.NO + otherPrefix + "20260331";
        String nextDayKey = RedisKeyConstants.NO + prefix + "20260401";
        keys.addAll(Arrays.asList(key, otherKey, nextDayKey));

        // 只在 try 块里替换 LocalDateTime.now()，其它静态方法走真实实现
        try (MockedStatic<LocalDateTime> localDateTime = mockStatic(LocalDateTime.class, CALLS_REAL_METHODS)) {
            // mock 方法（当前时间是 3 月 31 日）
            localDateTime.when(LocalDateTime::now).thenReturn(DAY);

            // 调用：同一天内生成
            String no1 = noRedisDAO.generate(prefix);
            String no2 = noRedisDAO.generate(prefix);
            String otherNo = noRedisDAO.generate(otherPrefix);
            // 断言：单号是前缀 + 当天日期 + 6 位序号；同一前缀自增，不同前缀各自计数
            assertEquals(prefix + "20260331000001", no1);
            assertEquals(prefix + "20260331000002", no2);
            assertEquals(otherPrefix + "20260331000001", otherNo);

            // mock 方法（当前时间到了次日）
            localDateTime.when(LocalDateTime::now).thenReturn(NEXT_DAY);
            // 调用：次日生成
            String nextDayNo = noRedisDAO.generate(prefix);
            // 断言：日期换成次日，序号从 1 重新开始
            assertEquals(prefix + "20260401000001", nextDayNo);
        }
        // 断言：Redis 里按前缀、日期各一个 key，值是当前序号，前一天的序号不受次日影响
        assertEquals("2", stringRedisTemplate.opsForValue().get(key));
        assertEquals("1", stringRedisTemplate.opsForValue().get(otherKey));
        assertEquals("1", stringRedisTemplate.opsForValue().get(nextDayKey));
        // 断言：过期时间是 1 天。Redis 按真实时钟计时，留出生成、读取的耗时，不要求正好是 86400 秒
        assertExpireNearOneDay(key);
        assertExpireNearOneDay(otherKey);
        assertExpireNearOneDay(nextDayKey);
    }

    @Test
    public void testGenerate_concurrent() throws Exception {
        // 准备参数
        String prefix = randomPrefix();
        int threadCount = 8;
        int countPerThread = 25;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);

        // 调用：多个线程同时生成同一前缀的单号
        Set<String> nos = new HashSet<>();
        try {
            List<Future<List<String>>> futures = new ArrayList<>();
            for (int i = 0; i < threadCount; i++) {
                Callable<List<String>> task = () -> {
                    List<String> result = new ArrayList<>();
                    for (int j = 0; j < countPerThread; j++) {
                        result.add(noRedisDAO.generate(prefix));
                    }
                    return result;
                };
                futures.add(executor.submit(task));
            }
            for (Future<List<String>> future : futures) {
                List<String> result = future.get(30, TimeUnit.SECONDS);
                result.forEach(no -> keys.add(getKey(no)));
                nos.addAll(result);
            }
        } finally {
            executor.shutdownNow();
        }
        // 断言：自增是原子的，单号没有重复
        assertEquals(threadCount * countPerThread, nos.size());
    }

    private void assertExpireNearOneDay(String key) {
        Long expire = stringRedisTemplate.getExpire(key, TimeUnit.SECONDS);
        assertNotNull(expire);
        long oneDaySeconds = TimeUnit.DAYS.toSeconds(1);
        assertTrue(expire > oneDaySeconds - EXPIRE_TOLERANCE_SECONDS && expire <= oneDaySeconds, "expire: " + expire);
    }

    private static String randomPrefix() {
        return "UT" + IdUtil.fastSimpleUUID().substring(0, 8).toUpperCase() + "_";
    }

    private static String getKey(String no) {
        return RedisKeyConstants.NO + no.substring(0, no.length() - SEQUENCE_LENGTH);
    }

}

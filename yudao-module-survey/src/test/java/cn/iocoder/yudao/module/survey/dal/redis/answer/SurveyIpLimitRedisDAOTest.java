package cn.iocoder.yudao.module.survey.dal.redis.answer;

import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseRedisUnitTest;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.runConcurrently;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyIpLimitRedisDAO} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(SurveyIpLimitRedisDAO.class)
public class SurveyIpLimitRedisDAOTest extends BaseRedisUnitTest {

    private static final Duration TIMEOUT = Duration.ofMinutes(1);

    @Resource
    private SurveyIpLimitRedisDAO ipLimitRedisDAO;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Test
    public void testTryAcquire_concurrently() throws Exception {
        // 准备参数
        String key = IdUtil.fastSimpleUUID();
        AtomicInteger successCount = new AtomicInteger();

        // 调用：库中已有 2 次，上限 5 次
        assertTrue(runConcurrently(20, index -> {
            if (ipLimitRedisDAO.tryAcquire(key, 5, TIMEOUT, () -> 2L)) {
                successCount.incrementAndGet();
            }
        }).isEmpty());
        // 断言
        assertEquals(3, successCount.get());
        assertEquals("5", stringRedisTemplate.opsForValue().get(key));
        assertTrue(stringRedisTemplate.getExpire(key) > 0);
    }

    @Test
    public void testTryAcquire_exists() {
        // 准备参数
        String key = IdUtil.fastSimpleUUID();
        assertTrue(ipLimitRedisDAO.tryAcquire(key, 3, TIMEOUT, () -> 1L));

        // 调用，并断言：计数键已存在时，不再查询数据库
        assertTrue(ipLimitRedisDAO.tryAcquire(key, 3, TIMEOUT, () -> fail("不应该查询数据库")));
        assertFalse(ipLimitRedisDAO.tryAcquire(key, 3, TIMEOUT, () -> fail("不应该查询数据库")));
    }

    @Test
    public void testRelease() {
        // 准备参数
        String key = IdUtil.fastSimpleUUID();

        // 调用：键不存在时不创建
        ipLimitRedisDAO.release(key);
        // 断言
        assertNotEquals(Boolean.TRUE, stringRedisTemplate.hasKey(key));

        // 调用，并断言：退回后可再次占用，且保留过期时间
        assertTrue(ipLimitRedisDAO.tryAcquire(key, 1, TIMEOUT, () -> 0L));
        assertFalse(ipLimitRedisDAO.tryAcquire(key, 1, TIMEOUT, () -> 0L));
        ipLimitRedisDAO.release(key);
        assertTrue(stringRedisTemplate.getExpire(key) > 0);
        assertTrue(ipLimitRedisDAO.tryAcquire(key, 1, TIMEOUT, () -> 0L));
    }

    @Test
    public void testFormatKey() {
        // 调用，并断言
        LocalDateTime beginTime = LocalDateTime.of(2026, 7, 25, 10, 0);
        assertEquals("survey:ip_limit:1:2:20260725100000:127.0.0.1",
                SurveyIpLimitRedisDAO.formatKey(1L, 2, beginTime, "127.0.0.1"));
        assertEquals("survey:device_limit:1:2:20260725100000:device",
                SurveyIpLimitRedisDAO.formatDeviceKey(1L, 2, beginTime, "device"));

        // 调用，并断言：不限周期时没有开始时间
        assertEquals("survey:ip_limit:1:0::127.0.0.1", SurveyIpLimitRedisDAO.formatKey(1L, 0, null, "127.0.0.1"));
    }

    @Test
    public void testGetCount() {
        // 准备参数
        String key = IdUtil.fastSimpleUUID();

        // 调用，并断言：不存在时为 0，且不创建计数键
        assertEquals(0L, ipLimitRedisDAO.getCount(key));
        assertNotEquals(Boolean.TRUE, stringRedisTemplate.hasKey(key));

        // 调用，并断言：已占用 1 次
        assertTrue(ipLimitRedisDAO.tryAcquire(key, 3, TIMEOUT, () -> 0L));
        assertEquals(1L, ipLimitRedisDAO.getCount(key));
    }

}

package cn.iocoder.yudao.module.survey.dal.redis.share;

import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseRedisUnitTest;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.SHARE_FAIL;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.runConcurrently;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyShareFailRedisDAO} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(SurveyShareFailRedisDAO.class)
public class SurveyShareFailRedisDAOTest extends BaseRedisUnitTest {

    private static final Duration TIMEOUT = Duration.ofMinutes(1);

    @Resource
    private SurveyShareFailRedisDAO shareFailRedisDAO;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Test
    public void testTryAttempt_lock() {
        // 准备参数
        String object = IdUtil.fastSimpleUUID();

        // 调用，并断言：连续失败 5 次后锁定，且会自动过期
        for (int i = 0; i < 5; i++) {
            assertTrue(shareFailRedisDAO.tryAttempt("test", object, 5, TIMEOUT));
        }
        assertFalse(shareFailRedisDAO.tryAttempt("test", object, 5, TIMEOUT));
        assertTrue(stringRedisTemplate.getExpire(String.format(SHARE_FAIL, "test", object)) > 0);

        // 调用，并断言：不影响其它场景、其它对象
        assertTrue(shareFailRedisDAO.tryAttempt("test2", object, 5, TIMEOUT));
        assertTrue(shareFailRedisDAO.tryAttempt("test", IdUtil.fastSimpleUUID(), 5, TIMEOUT));
    }

    @Test
    public void testTryAttempt_concurrently() throws Exception {
        // 准备参数
        String object = IdUtil.fastSimpleUUID();
        AtomicInteger successCount = new AtomicInteger();

        // 调用
        assertTrue(runConcurrently(20, index -> {
            if (shareFailRedisDAO.tryAttempt("test", object, 5, TIMEOUT)) {
                successCount.incrementAndGet();
            }
        }).isEmpty());
        // 断言
        assertEquals(5, successCount.get());
    }

    @Test
    public void testReleaseAttempt() {
        // 准备参数
        String object = IdUtil.fastSimpleUUID();
        String key = String.format(SHARE_FAIL, "test", object);

        // 调用：键不存在时不创建
        shareFailRedisDAO.releaseAttempt("test", object);
        // 断言
        assertNotEquals(Boolean.TRUE, stringRedisTemplate.hasKey(key));

        // 调用，并断言：成功后撤销，不累计
        for (int i = 0; i < 10; i++) {
            assertTrue(shareFailRedisDAO.tryAttempt("test", object, 5, TIMEOUT));
            shareFailRedisDAO.releaseAttempt("test", object);
        }
        assertTrue(stringRedisTemplate.getExpire(key) > 0);
    }

    @Test
    public void testClearAttempt() {
        // 准备参数
        String object = IdUtil.fastSimpleUUID();
        for (int i = 0; i < 5; i++) {
            assertTrue(shareFailRedisDAO.tryAttempt("test", object, 5, TIMEOUT));
        }

        // 调用
        shareFailRedisDAO.clearAttempt("test", object);
        // 断言：重新开始计数
        assertNotEquals(Boolean.TRUE, stringRedisTemplate.hasKey(String.format(SHARE_FAIL, "test", object)));
        assertTrue(shareFailRedisDAO.tryAttempt("test", object, 5, TIMEOUT));
    }

}

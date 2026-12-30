package cn.iocoder.yudao.module.exam.dal.redis.answer;

import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseRedisUnitTest;
import cn.iocoder.yudao.module.exam.dal.redis.RedisKeyConstants;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.TestPropertySource;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ExamAnswerAudioRedisDAO} 的单元测试
 *
 * @author 芋道源码
 */
@Import(ExamAnswerAudioRedisDAO.class)
@TestPropertySource(properties = "spring.main.allow-bean-definition-overriding=true") // 允许 Bean 覆盖，解决 BaseRedisUnitTest 里 redisTemplate 重复定义
public class ExamAnswerAudioRedisDAOTest extends BaseRedisUnitTest {

    /**
     * 用例专用的答卷编号，避免与其它用例共用 key
     */
    private final Long answerId = IdUtil.getSnowflakeNextId();

    @Resource
    private ExamAnswerAudioRedisDAO answerAudioRedisDAO;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @AfterEach
    public void tearDown() {
        stringRedisTemplate.delete(formatKey());
    }

    @Test
    public void testIncrementPlayCount_limit() {
        // 调用，并断言：没有播放过
        assertEquals(0, answerAudioRedisDAO.getPlayCount(answerId, 1L));
        assertTrue(answerAudioRedisDAO.getPlayCountMap(answerId).isEmpty());

        // 调用，并断言：未达到上限时递增，超过上限时返回 -1
        assertEquals(1, answerAudioRedisDAO.incrementPlayCount(answerId, 1L, 2));
        assertEquals(2, answerAudioRedisDAO.incrementPlayCount(answerId, 1L, 2));
        assertEquals(-1, answerAudioRedisDAO.incrementPlayCount(answerId, 1L, 2));
        assertEquals(-1, answerAudioRedisDAO.incrementPlayCount(answerId, 1L, 2));
        // 断言：超过上限的自增已回滚
        assertEquals(2, answerAudioRedisDAO.getPlayCount(answerId, 1L));
        // 断言：过期时间为 7 天
        Long expire = stringRedisTemplate.getExpire(formatKey(), TimeUnit.HOURS);
        assertTrue(expire >= 7 * 24 - 1 && expire <= 7 * 24, "expire: " + expire);
    }

    @Test
    public void testIncrementPlayCount_unlimited() {
        // 调用，并断言：上限为空、小于等于 0 时，只记录次数
        assertEquals(1, answerAudioRedisDAO.incrementPlayCount(answerId, 1L, null));
        assertEquals(2, answerAudioRedisDAO.incrementPlayCount(answerId, 1L, 0));
        assertEquals(3, answerAudioRedisDAO.incrementPlayCount(answerId, 1L, -1));
        assertEquals(1, answerAudioRedisDAO.incrementPlayCount(answerId, 2L, null));
        // 断言：各试题分别计数
        assertEquals(2, answerAudioRedisDAO.getPlayCountMap(answerId).size());
        assertEquals(3, answerAudioRedisDAO.getPlayCountMap(answerId).get(1L));
        assertEquals(1, answerAudioRedisDAO.getPlayCountMap(answerId).get(2L));
    }

    @Test
    public void testIncrementPlayCount_concurrent() throws Exception {
        // 准备参数
        int limit = 3;
        ExecutorService executor = Executors.newFixedThreadPool(8);

        // 调用：并发播放 40 次
        int successCount = 0;
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                futures.add(executor.submit(() -> answerAudioRedisDAO.incrementPlayCount(answerId, 1L, limit)));
            }
            for (Future<Integer> future : futures) {
                if (future.get(30, TimeUnit.SECONDS) > 0) {
                    successCount++;
                }
            }
        } finally {
            executor.shutdownNow();
        }
        // 断言：成功次数不超过上限，且失败的自增全部回滚
        assertEquals(limit, successCount);
        assertEquals(limit, answerAudioRedisDAO.getPlayCount(answerId, 1L));
    }

    private String formatKey() {
        return String.format(RedisKeyConstants.ANSWER_AUDIO_PLAY, answerId);
    }

}

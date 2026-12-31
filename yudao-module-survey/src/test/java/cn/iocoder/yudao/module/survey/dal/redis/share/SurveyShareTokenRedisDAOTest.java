package cn.iocoder.yudao.module.survey.dal.redis.share;

import cn.iocoder.yudao.framework.test.core.ut.BaseRedisUnitTest;
import cn.iocoder.yudao.module.survey.dal.redis.share.SurveyShareTokenRedisDAO.SurveyShareToken;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.SHARE_TOKEN;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyShareTokenRedisDAO} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(SurveyShareTokenRedisDAO.class)
public class SurveyShareTokenRedisDAOTest extends BaseRedisUnitTest {

    @Resource
    private SurveyShareTokenRedisDAO shareTokenRedisDAO;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Test
    public void testCreate() {
        // 准备参数
        SurveyShareToken shareToken = new SurveyShareToken().setScene(SurveyShareTokenRedisDAO.SCENE_FILL).setTenantId(1L)
                .setSurveyId(2L).setCode("code").setChannelCode("wechat").setRespondentId(3L).setExtKey("1001")
                .setAccessFingerprint("fingerprint");

        // 调用
        String token = shareTokenRedisDAO.create(shareToken);
        // 断言：完整保存，且每次生成不同的凭证
        assertEquals(token, shareToken.getToken());
        assertEquals(shareToken, shareTokenRedisDAO.get(token));
        assertNotEquals(token, shareTokenRedisDAO.create(new SurveyShareToken()));
        // 断言：会自动过期
        Long expire = stringRedisTemplate.getExpire(String.format(SHARE_TOKEN, token));
        assertTrue(expire > 0 && expire <= SurveyShareTokenRedisDAO.TIMEOUT.getSeconds(), String.valueOf(expire));
    }

    @Test
    public void testGet_notExists() {
        // 调用，并断言
        assertNull(shareTokenRedisDAO.get("notExists"));
    }

    @Test
    public void testRenew() {
        // mock 数据：即将过期
        String token = shareTokenRedisDAO.create(new SurveyShareToken());
        String key = String.format(SHARE_TOKEN, token);
        stringRedisTemplate.expire(key, Duration.ofMinutes(1));

        // 调用
        shareTokenRedisDAO.renew(token);
        // 断言
        assertTrue(stringRedisTemplate.getExpire(key) > Duration.ofHours(23).getSeconds());

        // 调用：已过期时不会重新创建
        stringRedisTemplate.delete(key);
        shareTokenRedisDAO.renew(token);
        // 断言
        assertNull(shareTokenRedisDAO.get(token));
    }

}

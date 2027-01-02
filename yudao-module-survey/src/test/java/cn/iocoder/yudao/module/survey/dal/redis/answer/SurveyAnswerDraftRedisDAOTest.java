package cn.iocoder.yudao.module.survey.dal.redis.answer;

import cn.hutool.core.util.IdUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseRedisUnitTest;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.ANSWER_DRAFT;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.choice;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.map;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyAnswerDraftRedisDAO} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(SurveyAnswerDraftRedisDAO.class)
public class SurveyAnswerDraftRedisDAOTest extends BaseRedisUnitTest {

    @Resource
    private SurveyAnswerDraftRedisDAO answerDraftRedisDAO;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Test
    public void testSaveAndGet() {
        // 准备参数
        Long surveyId = IdUtil.getSnowflakeNextId();
        SurveyAnswerDraftRedisDAO.DraftData draft = new SurveyAnswerDraftRedisDAO.DraftData().setVersion(2)
                .setAnswers(map("q_radio", choice("a"), "q_name", "张三")).setDuration(60)
                .setSavedAt(LocalDateTime.of(2026, 1, 10, 10, 30, 15));

        // 调用
        answerDraftRedisDAO.save(surveyId, "u:1", draft);
        // 断言：内容完整，7 天后过期
        assertEquals(draft, answerDraftRedisDAO.get(surveyId, "u:1"));
        Long expire = stringRedisTemplate.getExpire(String.format(ANSWER_DRAFT, surveyId, "u:1"));
        assertTrue(expire > Duration.ofDays(6).getSeconds() && expire <= Duration.ofDays(7).getSeconds());
        // 断言：按问卷与填写人隔离
        assertNull(answerDraftRedisDAO.get(surveyId, "r:1"));
        assertNull(answerDraftRedisDAO.get(surveyId + 1, "u:1"));
    }

    @Test
    public void testGetExistsIdentities() {
        // mock 数据
        Long surveyId = IdUtil.getSnowflakeNextId();
        SurveyAnswerDraftRedisDAO.DraftData draft = new SurveyAnswerDraftRedisDAO.DraftData().setVersion(1);
        answerDraftRedisDAO.save(surveyId, "u:1", draft);
        answerDraftRedisDAO.save(surveyId, "r:3", draft);
        answerDraftRedisDAO.save(surveyId + 1, "u:2", draft);

        // 调用，并断言：只返回本问卷存在草稿的填写人
        assertEquals(SetUtils.asSet("u:1", "r:3"),
                answerDraftRedisDAO.getExistsIdentities(surveyId, Arrays.asList("u:1", "u:2", "r:1", "r:3")));
        assertTrue(answerDraftRedisDAO.getExistsIdentities(surveyId, Collections.emptyList()).isEmpty());
    }

    @Test
    public void testDelete() {
        // mock 数据
        Long surveyId = IdUtil.getSnowflakeNextId();
        SurveyAnswerDraftRedisDAO.DraftData draft = new SurveyAnswerDraftRedisDAO.DraftData().setVersion(1);
        answerDraftRedisDAO.save(surveyId, "u:1", draft);
        answerDraftRedisDAO.save(surveyId, "r:1", draft);

        // 调用
        answerDraftRedisDAO.delete(surveyId, "u:1");
        // 断言：不影响其它填写人
        assertNull(answerDraftRedisDAO.get(surveyId, "u:1"));
        assertNotNull(answerDraftRedisDAO.get(surveyId, "r:1"));
    }

    @Test
    public void testBuildIdentity() {
        // 准备参数
        SurveyRespondentDO respondent = new SurveyRespondentDO().setId(2L);

        // 调用，并断言：内部员工优先按用户编号，登记为填报对象前后保持一致
        assertEquals("u:1", SurveyAnswerDraftRedisDAO.buildIdentity(1L, null));
        assertEquals("u:1", SurveyAnswerDraftRedisDAO.buildIdentity(1L, respondent));
        assertEquals("r:2", SurveyAnswerDraftRedisDAO.buildIdentity(null, respondent));
        assertNull(SurveyAnswerDraftRedisDAO.buildIdentity(null, null));
    }

    @Test
    public void testBuildIdentity_wechat() {
        // 准备参数
        SurveyRespondentDO respondent = new SurveyRespondentDO().setId(2L);

        // 调用，并断言：只保存 openid 的摘要
        String identity = SurveyAnswerDraftRedisDAO.buildIdentity(null, null, "openid");
        assertEquals("wx:" + DigestUtil.sha256Hex("openid"), identity);
        assertNotEquals(identity, SurveyAnswerDraftRedisDAO.buildIdentity(null, null, "openid2"));

        // 调用，并断言：已有员工、填报对象身份时，优先使用原身份
        assertEquals("u:1", SurveyAnswerDraftRedisDAO.buildIdentity(1L, null, "openid"));
        assertEquals("r:2", SurveyAnswerDraftRedisDAO.buildIdentity(null, respondent, "openid"));

        // 调用，并断言：没有微信授权
        assertNull(SurveyAnswerDraftRedisDAO.buildIdentity(null, null, null));
        assertNull(SurveyAnswerDraftRedisDAO.buildIdentity(null, null, ""));
    }

}

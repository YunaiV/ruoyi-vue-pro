package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyAnswerDraftRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyAnswerOpenTimeRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyDrawPoolRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyIpLimitRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyUploadSizeRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.survey.SurveyHttpOptionRedisDAO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.ai.core.SurveyAiClient;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryServiceImpl;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerUpdateServiceImpl;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerSubmitReqBO;
import cn.iocoder.yudao.module.survey.service.group.SurveyGroupService;
import cn.iocoder.yudao.module.survey.service.ocr.SurveyOcrService;
import cn.iocoder.yudao.module.survey.service.sensitiveword.SurveySensitiveWordService;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.survey.service.template.SurveyTemplateService;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookLogService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import cn.iocoder.yudao.module.system.api.mail.MailSendApi;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.sms.SmsCodeApi;
import cn.iocoder.yudao.module.system.api.social.SocialClientApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.SHARE_NOT_OPEN;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OWNER_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 问卷彻底删除与甄别提交并发时的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyServiceImpl.class, SurveyPermissionServiceImpl.class, SurveyAnswerQueryServiceImpl.class,
        SurveyAnswerUpdateServiceImpl.class, SurveyAnswerDraftRedisDAO.class, SurveyIpLimitRedisDAO.class,
        SurveyAnswerOpenTimeRedisDAO.class, SurveyDrawPoolRedisDAO.class, SurveyUploadSizeRedisDAO.class,
        SurveyProperties.class, SurveyTestData.TenantConfiguration.class,
        SurveyOptionSourceServiceImpl.class})
@MockitoBean(types = {SurveyVersionService.class, SurveyGroupService.class, SurveyTemplateService.class,
        SurveySensitiveWordService.class, SurveyOptionQuotaService.class, SurveyWebhookLogService.class, SurveyRespondentService.class,
        SurveyStatisticsService.class, SurveyAiClient.class, PermissionApi.class,
        AdminUserApi.class, DeptApi.class, FileApi.class, MailSendApi.class, NotifyMessageSendApi.class,
        SmsCodeApi.class, WebProperties.class, SocialClientApi.class,
        SurveyHttpOptionRedisDAO.class, DictDataApi.class, SurveyOcrService.class})
public class SurveyPurgeConcurrentTest extends BaseDbAndRedisUnitTest {

    private static final int ROUND_COUNT = 5;

    @Resource
    private SurveyServiceImpl surveyService;
    @Resource
    private SurveyAnswerUpdateServiceImpl answerUpdateService;

    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    public void testDeleteSurveyPermanently_concurrentWithScreenedSubmit() throws Exception {
        for (int i = 0; i < ROUND_COUNT; i++) {
            // mock 数据：收集中的问卷
            SurveyDO survey = createSurvey(SurveyStatusEnum.COLLECTING);

            // 调用：暂停并彻底删除，同时有 5 份甄别淘汰的答卷提交
            List<Throwable> errors = runConcurrently(6, index -> {
                if (index == 0) {
                    surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                            .setStatus(SurveyStatusEnum.PAUSED.getStatus()));
                    surveyService.deleteSurvey(survey.getId(), OWNER_ID);
                    surveyService.deleteSurveyPermanently(survey.getId(), survey.getTitle(), OWNER_ID);
                } else {
                    answerUpdateService.submitAnswer(new SurveyAnswerSubmitReqBO().setSurvey(survey).setSchema(buildSchema())
                            .setAnswer(buildAnswer(survey.getId(), "q_radio", choice("c"))
                                    .setStatus(SurveyAnswerStatusEnum.SCREENED.getStatus()))
                            .setSlots(Collections.emptyList()));
                }
            });

            // 断言：提交要么在暂停之前完成并随问卷清除，要么被拒绝，不留下孤立的答卷
            errors.forEach(error -> assertEquals(SHARE_NOT_OPEN.getCode(),
                    assertInstanceOf(ServiceException.class, error).getCode()));
            assertNull(surveyMapper.selectById(survey.getId()));
            assertEquals(0L, answerMapper.selectCount("survey_id", survey.getId()));
        }
    }

    private SurveyDO createSurvey(SurveyStatusEnum status) {
        SurveyDO survey = buildSurvey(new SurveyDO.Collect()).setStatus(status.getStatus());
        surveyMapper.insert(survey);
        return survey;
    }

}

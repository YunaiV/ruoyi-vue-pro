package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTxServiceImpl;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerSubmitBO;
import cn.iocoder.yudao.module.survey.service.group.SurveyGroupService;
import cn.iocoder.yudao.module.survey.service.template.SurveyTemplateService;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookLogService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.PUBLIC_NOT_OPEN;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OWNER_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 问卷彻底删除与恢复、甄别提交并发时的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyServiceImpl.class, SurveyPermissionServiceImpl.class, SurveyAnswerTxServiceImpl.class,
        SurveyTestData.TenantConfiguration.class})
public class SurveyPurgeConcurrentTest extends BaseDbUnitTest {

    private static final int ROUND_COUNT = 5;

    @Resource
    private SurveyServiceImpl surveyService;
    @Resource
    private SurveyAnswerTxServiceImpl answerTxService;

    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;

    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private SurveyGroupService groupService;
    @MockitoBean
    private SurveyTemplateService templateService;
    @MockitoBean
    private SurveyMessageService messageService;
    @MockitoBean
    private SurveyOptionQuotaService optionQuotaService;
    @MockitoBean
    private SurveyWebhookLogService webhookLogService;
    @MockitoBean
    private PermissionApi permissionApi;
    @MockitoBean
    private AdminUserApi adminUserApi;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    public void testDeleteSurveyPermanently_concurrentWithRestore() throws Exception {
        for (int i = 0; i < ROUND_COUNT; i++) {
            // mock 数据：回收站中有 1 份答卷的问卷
            SurveyDO survey = createSurvey(SurveyStatusEnum.PAUSED);
            answerMapper.insert(buildAnswer(survey.getId(), "q_radio", choice("a")));
            surveyService.deleteSurvey(OWNER_ID, survey.getId());

            // 调用
            List<Throwable> errors = runConcurrently(2, index -> {
                if (index == 0) {
                    surveyService.deleteSurveyPermanently(OWNER_ID, survey.getId(), survey.getTitle());
                } else {
                    surveyService.restoreSurvey(OWNER_ID, survey.getId());
                }
            });

            // 断言：只有一方成功，不会恢复出一份数据已被清除的问卷
            assertEquals(1, errors.size(), errors::toString);
            assertInstanceOf(ServiceException.class, errors.get(0));
            SurveyDO dbSurvey = surveyMapper.selectById(survey.getId());
            if (dbSurvey != null) {
                assertEquals(SurveyStatusEnum.PAUSED.getStatus(), dbSurvey.getStatus());
                assertEquals(1L, answerMapper.selectCount("survey_id", survey.getId()));
            } else {
                assertNull(surveyMapper.selectRecycledById(survey.getId()));
                assertEquals(0L, answerMapper.selectCount("survey_id", survey.getId()));
            }
        }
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
                    surveyService.deleteSurvey(OWNER_ID, survey.getId());
                    surveyService.deleteSurveyPermanently(OWNER_ID, survey.getId(), survey.getTitle());
                } else {
                    answerTxService.submitAnswer(new SurveyAnswerSubmitBO().setSurvey(survey).setSchema(buildSchema())
                            .setAnswer(buildAnswer(survey.getId(), "q_radio", choice("c"))
                                    .setStatus(SurveyAnswerStatusEnum.SCREENED.getStatus()))
                            .setSlots(Collections.emptyList()));
                }
            });

            // 断言：提交要么在暂停之前完成并随问卷清除，要么被拒绝，不留下孤立的答卷
            errors.forEach(error -> assertEquals(PUBLIC_NOT_OPEN.getCode(),
                    assertInstanceOf(ServiceException.class, error).getCode()));
            assertNull(surveyMapper.selectRecycledById(survey.getId()));
            assertEquals(0L, answerMapper.selectCount("survey_id", survey.getId()));
        }
    }

    private SurveyDO createSurvey(SurveyStatusEnum status) {
        SurveyDO survey = buildSurvey(new SurveyDO.Collect()).setStatus(status.getStatus());
        surveyMapper.insert(survey);
        return survey;
    }

}

package cn.iocoder.yudao.module.survey.service.home;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.home.vo.SurveyHomeSummaryRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.home.vo.SurveyHomeTrendRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyPermissionMapper;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link SurveyHomeServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyHomeServiceImpl.class, SurveyTestData.TenantConfiguration.class})
public class SurveyHomeServiceImplTest extends BaseDbUnitTest {

    @Resource
    private SurveyHomeServiceImpl homeService;
    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyPermissionMapper permissionMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;

    @BeforeEach
    public void setUp() {
        initContext();
    }

    @AfterEach
    public void tearDown() {
        clearContext();
    }

    @Test
    public void testSummaryAndTrend() {
        // mock 数据：自己负责、可看数据的协作、仅编辑的协作、无关的问卷，各有一份今日答卷
        createSurvey(OWNER_ID, null, SurveyStatusEnum.COLLECTING);
        createSurvey(OTHER_USER_ID, SurveyPermissionLevelEnum.READ, SurveyStatusEnum.COLLECTING);
        createSurvey(OTHER_USER_ID, SurveyPermissionLevelEnum.WRITE, SurveyStatusEnum.COLLECTING);
        Long strangerId = createSurvey(OTHER_USER_ID, null, SurveyStatusEnum.COLLECTING);
        // 其他租户的问卷
        TenantContextHolder.setTenantId(OTHER_TENANT_ID);
        createSurvey(OWNER_ID, null, SurveyStatusEnum.COLLECTING);
        TenantContextHolder.setTenantId(TENANT_ID);
        answerMapper.insert(buildAnswer(strangerId, SurveyAnswerStatusEnum.VALID));

        // 调用，并断言：仅编辑的协作不计入汇总
        SurveyHomeSummaryRespVO summary = homeService.getSummary(OWNER_ID);
        assertEquals(2, summary.getSurveyCount());
        assertEquals(2, summary.getCollectingCount());
        assertEquals(2, summary.getAnswerCount());
        assertEquals(2, summary.getTodayAnswerCount());
        // 仅编辑的协作仍出现在最近编辑
        assertEquals(3, surveyMapper.selectRecentList(OWNER_ID, null, 10).size());
        // 趋势补齐没有答卷的日期
        List<SurveyHomeTrendRespVO> trend = homeService.getTrend(OWNER_ID, 7);
        assertEquals(7, trend.size());
        assertEquals(LocalDate.now().minusDays(6).toString(), trend.get(0).getDate());
        assertEquals(0, trend.get(0).getCount());
        assertEquals(2, trend.get(6).getCount());
    }

    @Test
    public void testGetTrend_excluded() {
        // mock 数据：负责人同时有协作权限，只统计一次
        Long ownedId = createSurvey(OWNER_ID, SurveyPermissionLevelEnum.ADMIN, SurveyStatusEnum.COLLECTING);
        // mock 数据：同一问卷的其他协作者、作废与已删除的答卷，都不影响数量
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(ownedId).setUserId(OTHER_USER_ID)
                .setLevel(SurveyPermissionLevelEnum.READ.getLevel()));
        answerMapper.insert(buildAnswer(ownedId, SurveyAnswerStatusEnum.INVALID));
        SurveyAnswerDO deletedAnswer = buildAnswer(ownedId, SurveyAnswerStatusEnum.VALID);
        answerMapper.insert(deletedAnswer);
        answerMapper.deleteById(deletedAnswer.getId());
        // mock 数据：问卷在回收站、协作权限已删除的，不统计
        surveyMapper.deleteById(createSurvey(OWNER_ID, null, SurveyStatusEnum.PAUSED));
        Long removedId = createSurvey(OTHER_USER_ID, SurveyPermissionLevelEnum.READ, SurveyStatusEnum.COLLECTING);
        permissionMapper.deleteListBySurveyId(removedId);

        // 调用
        List<SurveyHomeTrendRespVO> trend = homeService.getTrend(OWNER_ID, 1);
        // 断言
        assertEquals(1, trend.size());
        assertEquals(1, trend.get(0).getCount());
    }

    private Long createSurvey(Long ownerId, SurveyPermissionLevelEnum level, SurveyStatusEnum status) {
        SurveyDO survey = buildSurvey().setOwnerId(ownerId).setStatus(status.getStatus()).setAnswerCount(1);
        surveyMapper.insert(survey);
        if (level != null) {
            permissionMapper.insert(new SurveyPermissionDO().setSurveyId(survey.getId()).setUserId(OWNER_ID)
                    .setLevel(level.getLevel()));
        }
        answerMapper.insert(buildAnswer(survey.getId(), SurveyAnswerStatusEnum.VALID));
        return survey.getId();
    }

}

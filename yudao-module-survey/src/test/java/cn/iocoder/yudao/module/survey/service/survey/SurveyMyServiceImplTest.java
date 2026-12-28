package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.my.SurveyMyAnswerDetailRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.my.SurveyMyRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.my.SurveyMySubmitReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.my.SurveyMyUploadReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyTargetDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyTargetMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyVersionMapper;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.service.answer.SurveySubmitService;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import cn.iocoder.yudao.module.survey.service.open.SurveyFormService;
import cn.iocoder.yudao.module.survey.service.open.SurveyUploadService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.buildAnswer;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.buildSchema;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.buildSurvey;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OTHER_TENANT_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link SurveyMyServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyMyServiceImpl.class, SurveyTestData.TenantConfiguration.class})
public class SurveyMyServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 200L;

    @Resource
    private SurveyMyServiceImpl myService;

    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyVersionMapper versionMapper;
    @Resource
    private SurveyTargetMapper targetMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;

    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private SurveyTargetService targetService;
    @MockitoBean
    private SurveyFormService formService;
    @MockitoBean
    private SurveyUploadService uploadService;
    @MockitoBean
    private SurveySubmitService submitService;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    public void testGetTodoPage() {
        // mock 数据：全员问卷
        SurveyDO all = createSurvey(SurveyTargetScopeEnum.ALL, null);
        // mock 数据：指定成员且在名单中，临期
        SurveyDO specified = createSurvey(SurveyTargetScopeEnum.SPECIFIED, LocalDateTime.now().plusDays(1));
        createTarget(specified, SurveyTargetSourceEnum.ASSIGNED, 0);
        // mock 数据：不在名单、已从名单移除、已达填写上限、已截止、已满额
        createSurvey(SurveyTargetScopeEnum.SPECIFIED, null);
        createTarget(createSurvey(SurveyTargetScopeEnum.SPECIFIED, null), SurveyTargetSourceEnum.AUTO, 0);
        createTarget(createSurvey(SurveyTargetScopeEnum.ALL, null), SurveyTargetSourceEnum.AUTO, 1);
        createSurvey(SurveyTargetScopeEnum.ALL, LocalDateTime.now().minusMinutes(1));
        SurveyDO full = createSurvey(SurveyTargetScopeEnum.ALL, null);
        surveyMapper.updateById(new SurveyDO().setId(full.getId()).setMaxAnswerCount(5).setAnswerCount(5));
        // mock 数据：其它租户
        TenantContextHolder.setTenantId(OTHER_TENANT_ID);
        createSurvey(SurveyTargetScopeEnum.ALL, null);
        TenantContextHolder.setTenantId(TENANT_ID);

        // 调用
        PageResult<SurveyMyRespVO> pageResult = myService.getTodoPage(USER_ID, new PageParam());
        // 断言：临期优先
        assertEquals(2, pageResult.getTotal());
        assertEquals(Arrays.asList(specified.getId(), all.getId()),
                convertList(pageResult.getList(), SurveyMyRespVO::getSurveyId));
    }

    @Test
    public void testGetDonePage() {
        // mock 数据：实名与匿名各一份，另有一份未填
        SurveyDO named = createSurvey(SurveyTargetScopeEnum.ALL, null);
        createTarget(named, SurveyTargetSourceEnum.AUTO, 1);
        SurveyDO anonymous = createSurvey(SurveyTargetScopeEnum.ALL, null);
        surveyMapper.updateById(new SurveyDO().setId(anonymous.getId()).setAnonymous(true));
        createTarget(anonymous, SurveyTargetSourceEnum.AUTO, 1);
        createTarget(createSurvey(SurveyTargetScopeEnum.ALL, null), SurveyTargetSourceEnum.ASSIGNED, 0);

        // 调用
        PageResult<SurveyMyRespVO> pageResult = myService.getDonePage(USER_ID, new PageParam());
        // 断言
        assertEquals(Arrays.asList(anonymous.getId(), named.getId()),
                convertList(pageResult.getList(), SurveyMyRespVO::getSurveyId));
        assertNull(pageResult.getList().get(0).getLastSubmitTime());
        assertNotNull(pageResult.getList().get(1).getLastSubmitTime());
        assertFalse(pageResult.getList().get(1).getCanSubmit());
    }

    @Test
    public void testGetPage_publishedTitle() {
        // mock 数据：待填、已填各一份，发布后都修改了草稿标题
        SurveyDO todo = createSurvey(SurveyTargetScopeEnum.ALL, null);
        publishSurvey(todo, "发布版待填");
        SurveyDO done = createSurvey(SurveyTargetScopeEnum.ALL, null);
        publishSurvey(done, "发布版已填");
        createTarget(done, SurveyTargetSourceEnum.AUTO, 1);
        // mock 数据：旧问卷缺少版本记录
        SurveyDO legacy = createSurvey(SurveyTargetScopeEnum.ALL, null);
        surveyMapper.updateById(new SurveyDO().setId(legacy.getId()).setVersion(-1)
                .setTitle("旧问卷"));

        // 调用
        PageResult<SurveyMyRespVO> todoPage = myService.getTodoPage(USER_ID, new PageParam());
        PageResult<SurveyMyRespVO> donePage = myService.getDonePage(USER_ID, new PageParam());
        // 断言：不展示草稿标题，旧问卷保留在列表中
        assertEquals(2, todoPage.getTotal());
        assertEquals(Arrays.asList("旧问卷", "发布版待填"),
                convertList(todoPage.getList(), SurveyMyRespVO::getTitle));
        assertEquals(1, donePage.getTotal());
        assertEquals(Collections.singletonList("发布版已填"),
                convertList(donePage.getList(), SurveyMyRespVO::getTitle));
    }

    @Test
    public void testSubmit_notTarget() {
        // mock 数据
        SurveyDO survey = createSurvey(SurveyTargetScopeEnum.SPECIFIED, null);
        SurveyMySubmitReqVO reqVO = new SurveyMySubmitReqVO().setSurveyId(survey.getId());

        // 调用，并断言异常：不在名单、已从名单移除
        assertServiceException(() -> myService.submit(USER_ID, reqVO, "127.0.0.1", ""), INTERNAL_NOT_TARGET);
        when(targetService.getTargetByUserId(survey.getId(), USER_ID)).thenReturn(
                new SurveyTargetDO().setSource(SurveyTargetSourceEnum.AUTO.getSource()));
        assertServiceException(() -> myService.submit(USER_ID, reqVO, "127.0.0.1", ""), INTERNAL_NOT_TARGET);

        // mock 数据：公开问卷不能走内部填报
        surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                .setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode()));

        // 调用，并断言异常
        assertServiceException(() -> myService.submit(USER_ID, reqVO, "127.0.0.1", ""), PUBLIC_CODE_INVALID);
        // 断言：没有进入提交
        verifyNoInteractions(submitService);
    }

    @Test
    public void testSubmit_success() {
        // mock 数据
        SurveyDO survey = createSurvey(SurveyTargetScopeEnum.SPECIFIED, null);
        SurveyTargetDO target = new SurveyTargetDO().setSource(SurveyTargetSourceEnum.ASSIGNED.getSource());
        when(targetService.getTargetByUserId(survey.getId(), USER_ID)).thenReturn(target);

        // 调用
        myService.submit(USER_ID, new SurveyMySubmitReqVO().setSurveyId(survey.getId()).setVersion(1)
                .setClientAnswerId("client-1"), "127.0.0.1", "agent");
        // 断言：填写人与填报对象由后端确定
        ArgumentCaptor<SurveySubmitReqBO> captor = ArgumentCaptor.forClass(SurveySubmitReqBO.class);
        verify(submitService).submit(captor.capture());
        assertEquals(USER_ID, captor.getValue().getUserId());
        assertSame(target, captor.getValue().getTarget());
        assertEquals(1, captor.getValue().getVersion());
        assertEquals("client-1", captor.getValue().getClientAnswerId());
    }

    @Test
    public void testUploadFile() {
        // mock 数据
        SurveyDO survey = createSurvey(SurveyTargetScopeEnum.ALL, null);
        // 准备参数
        SurveyMyUploadReqVO reqVO = new SurveyMyUploadReqVO();
        reqVO.setSurveyId(survey.getId());
        reqVO.setVersion(10);
        reqVO.setQuestionKey("q_upload");

        // 调用
        myService.uploadFile(USER_ID, reqVO);
        // 断言：按打开表单时的版本校验附件
        verify(uploadService).uploadFile(any(), eq(10), eq("q_upload"), any());

        // mock 方法：已达填写上限
        when(targetService.getTargetByUserId(survey.getId(), USER_ID)).thenReturn(
                new SurveyTargetDO().setSubmitCount(1));

        // 调用，并断言异常
        assertServiceException(() -> myService.uploadFile(USER_ID, reqVO), PUBLIC_LIMIT_EXCEEDED);
        // 断言：没有再次上传
        verify(uploadService).uploadFile(any(), any(), any(), any());
    }

    @Test
    public void testGetAnswer_other() {
        // mock 数据：其他人的答卷
        SurveyDO survey = createSurvey(SurveyTargetScopeEnum.ALL, null);
        SurveyAnswerDO answer = buildAnswer(survey.getId(), "q_name", "张三").setUserId(USER_ID + 1);
        answerMapper.insert(answer);

        // 调用，并断言异常：不能查看其他人的答卷
        assertServiceException(() -> myService.getAnswer(USER_ID, survey.getId(), answer.getClientAnswerId()), ANSWER_NOT_EXISTS);

        // 调用，并断言：列表中也没有其他人的答卷
        assertEquals(Collections.emptyList(), myService.getAnswerList(USER_ID, survey.getId()));
    }

    @Test
    public void testGetAnswer_own() {
        // mock 数据
        SurveyDO survey = createSurvey(SurveyTargetScopeEnum.ALL, null);
        SurveyAnswerDO answer = buildAnswer(survey.getId(), "q_name", "张三").setUserId(USER_ID);
        answerMapper.insert(answer);
        // mock 方法
        when(versionService.getSchema(survey.getId(), answer.getVersion())).thenReturn(buildSchema());

        // 调用
        SurveyMyAnswerDetailRespVO result = myService.getAnswer(USER_ID, survey.getId(), answer.getClientAnswerId());
        // 断言：没有开启测评结果时，不返回得分
        assertEquals("张三", result.getAnswers().get("q_name"));
        assertNull(result.getEvaluation());

        // mock 数据：问卷移入回收站
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setStatus(SurveyStatusEnum.RECYCLED.getStatus()));

        // 调用，并断言异常：看不到答卷详情
        assertServiceException(() -> myService.getAnswer(USER_ID, survey.getId(), answer.getClientAnswerId()),
                ANSWER_NOT_EXISTS);

        // 调用，并断言：答卷列表为空
        assertEquals(Collections.emptyList(), myService.getAnswerList(USER_ID, survey.getId()));

        // mock 数据：恢复问卷，改为匿名答卷
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setStatus(SurveyStatusEnum.PAUSED.getStatus()));
        answerMapper.updateById(new SurveyAnswerDO().setId(answer.getId()).setAnonymous(true));

        // 调用，并断言异常
        assertServiceException(() -> myService.getAnswer(USER_ID, survey.getId(), answer.getClientAnswerId()),
                ANSWER_NOT_EXISTS);
    }

    private SurveyDO createSurvey(SurveyTargetScopeEnum targetScope, LocalDateTime endTime) {
        SurveyDO survey = buildSurvey(new SurveyDO.Collect()).setTargetScope(targetScope.getScope())
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setPerTargetLimit(1).setEndTime(endTime);
        survey.setCreator("");
        surveyMapper.insert(survey);
        return survey;
    }

    /**
     * 发布问卷，再把主档标题改为未发布的草稿标题
     */
    private void publishSurvey(SurveyDO survey, String title) {
        SurveyVersionDO version = new SurveyVersionDO().setSurveyId(survey.getId()).setVersion(1).setTitle(title)
                .setDescription("").setAnonymous(false).setContent(new SurveySchema());
        version.setCreator("");
        versionMapper.insert(version);
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setVersion(version.getVersion())
                .setTitle("未发布的草稿标题"));
    }

    private void createTarget(SurveyDO survey, SurveyTargetSourceEnum source, int submitCount) {
        SurveyTargetDO target = new SurveyTargetDO().setSurveyId(survey.getId()).setUserId(USER_ID)
                .setTargetType(SurveyTargetTypeEnum.INTERNAL.getType()).setSource(source.getSource())
                .setSubmitCount(submitCount).setLastSubmitTime(submitCount > 0 ? LocalDateTime.now() : null);
        target.setCreator("");
        targetMapper.insert(target);
    }

}

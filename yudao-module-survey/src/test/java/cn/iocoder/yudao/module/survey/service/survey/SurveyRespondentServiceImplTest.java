package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyMailInviteSendReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyMailSubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentCreateUserListReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentExternalSaveReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentImportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentRemindReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentUnfilledCountRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyRespondentMapper;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyAnswerDraftRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyIpLimitRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.survey.SurveyHttpOptionRedisDAO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentFillStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryServiceImpl;
import cn.iocoder.yudao.module.survey.service.ocr.SurveyOcrService;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyRespondentSheetRespBO;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyUnfilledUserRespBO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import cn.iocoder.yudao.module.system.api.mail.MailSendApi;
import cn.iocoder.yudao.module.system.api.mail.dto.MailSendSingleToUserReqDTO;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.apache.fesod.sheet.FesodSheet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyMailInviteSendReqVO.*;
import static cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentRemindReqVO.CHANNEL_MAIL;
import static cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentRemindReqVO.CHANNEL_NOTIFY;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OWNER_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyRespondentServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyRespondentServiceImpl.class, SurveyAnswerQueryServiceImpl.class, SurveyAnswerDraftRedisDAO.class,
        SurveyIpLimitRedisDAO.class, SurveyProperties.class, SurveyTestData.TenantConfiguration.class,
        SurveyOptionSourceServiceImpl.class})
@MockitoBean(types = {SurveyStatisticsService.class, FileApi.class,
        SurveyHttpOptionRedisDAO.class, DictDataApi.class, SurveyOcrService.class})
public class SurveyRespondentServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final List<String> HEADS = Arrays.asList("凭证（留空时自动生成）", "姓名", "邮箱");

    @MockitoSpyBean
    private SurveyRespondentServiceImpl respondentService;

    @Resource
    private SurveyRespondentMapper respondentMapper;
    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;
    @Resource
    private SurveyAnswerDraftRedisDAO answerDraftRedisDAO;

    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private SurveyOptionQuotaService optionQuotaService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private PermissionApi permissionApi;
    @MockitoBean
    private MailSendApi mailSendApi;
    @MockitoBean
    private NotifyMessageSendApi notifyMessageSendApi;
    @MockitoBean
    private WebProperties webProperties;

    private SurveyDO survey;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        setLoginUser(OWNER_ID);
        survey = buildSurvey(new SurveyDO.Collect()).setCode("Ab12Cd34");
        surveyMapper.insert(survey);
        when(permissionService.validateSurveyReadable(any(), any())).thenReturn(survey);
        when(permissionService.validateSurveyWritable(any(), any())).thenReturn(survey);
        when(versionService.getPublishedTitle(any())).thenReturn("发布版标题");
        WebProperties.Ui ui = new WebProperties.Ui();
        ui.setUrl("https://www.iocoder.cn/");
        when(webProperties.getAdminUi()).thenReturn(ui);
    }

    @AfterEach
    public void tearDown() {
        // 还原 mockAfterSelect 替换的 Mapper，避免影响共用 Spring 上下文的用例
        ReflectionTestUtils.setField(respondentService, "respondentMapper", respondentMapper);
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    public void testValidateUserRespondent() {
        // mock 数据：10 在名单中，11 已移出名单
        SurveyRespondentDO respondent = createRespondent(10L, SurveyRespondentSourceEnum.ASSIGNED, 0);
        SurveyRespondentDO autoRespondent = createRespondent(11L, SurveyRespondentSourceEnum.AUTO, 1);

        // 调用，并断言：全员问卷，首次填写的员工没有填报对象
        survey.setRespondentScope(SurveyRespondentScopeEnum.ALL.getScope());
        assertEquals(autoRespondent.getId(), respondentService.validateUserRespondent(survey, 11L).getId());
        assertNull(respondentService.validateUserRespondent(survey, 12L));

        // 调用，并断言：指定成员的问卷，在名单中
        survey.setRespondentScope(SurveyRespondentScopeEnum.SPECIFIED.getScope());
        assertEquals(respondent.getId(), respondentService.validateUserRespondent(survey, 10L).getId());

        // 调用，并断言异常：已移出名单、不在名单
        assertServiceException(() -> respondentService.validateUserRespondent(survey, 11L), INTERNAL_NOT_RESPONDENT);
        assertServiceException(() -> respondentService.validateUserRespondent(survey, 12L), INTERNAL_NOT_RESPONDENT);
    }

    @Test
    public void testCreateUserRespondentList_success() {
        // mock 数据：10 已自动登记且提交过，11 已在名单
        SurveyRespondentDO autoRespondent = createRespondent(10L, SurveyRespondentSourceEnum.AUTO, 2);
        createRespondent(11L, SurveyRespondentSourceEnum.ASSIGNED, 0);
        // mock 方法：13 已停用
        when(adminUserApi.getUserList(anyCollection())).thenReturn(Arrays.asList(buildUser(10L, true),
                buildUser(11L, true), buildUser(12L, true), buildUser(13L, false)));

        // 调用
        Integer count = respondentService.createUserRespondentList(new SurveyRespondentCreateUserListReqVO()
                .setSurveyId(survey.getId()).setUserIds(SetUtils.asSet(10L, 11L, 12L, 13L)), OWNER_ID);
        // 断言：新增 12、升级 10，已提交次数保留
        assertEquals(2, count);
        assertEquals(3, respondentMapper.selectCount());
        SurveyRespondentDO respondent = respondentMapper.selectById(autoRespondent.getId());
        assertEquals(SurveyRespondentSourceEnum.ASSIGNED.getSource(), respondent.getSource());
        assertEquals(2, respondent.getSubmitCount());
    }

    @Test
    public void testCreateUserRespondentList_deptAndRole() {
        // mock 方法：部门 100 有下级部门 101，角色 1 包含用户 11、12、13；用户 13 已停用
        when(deptApi.getChildDeptList(eq(Collections.singleton(100L))))
                .thenReturn(Collections.singletonList(new DeptRespDTO().setId(101L)));
        when(adminUserApi.getUserListByDeptIds(eq(SetUtils.asSet(100L, 101L))))
                .thenReturn(Arrays.asList(buildUser(10L, true), buildUser(11L, true)));
        when(permissionApi.getUserRoleIdListByRoleIds(eq(Collections.singleton(1L)))).thenReturn(SetUtils.asSet(11L, 12L, 13L));
        when(adminUserApi.getUserList(eq(SetUtils.asSet(11L, 12L, 13L, 14L)))).thenReturn(Arrays.asList(
                buildUser(11L, true), buildUser(12L, true), buildUser(13L, false), buildUser(14L, true)));

        // 调用：同时选择用户、部门与角色
        Integer count = respondentService.createUserRespondentList(new SurveyRespondentCreateUserListReqVO()
                .setSurveyId(survey.getId()).setUserIds(Collections.singleton(14L))
                .setDeptIds(Collections.singleton(100L)).setRoleIds(Collections.singleton(1L)), OWNER_ID);
        // 断言：重复的只新增一次，已停用的不新增
        assertEquals(4, count);
        assertEquals(SetUtils.asSet(10L, 11L, 12L, 14L),
                convertSet(respondentMapper.selectList(), SurveyRespondentDO::getUserId));
    }

    @Test
    public void testCreateUserRespondentList_roleEmpty() {
        // mock 方法：角色下没有用户
        when(permissionApi.getUserRoleIdListByRoleIds(anyCollection())).thenReturn(Collections.emptySet());

        // 调用
        Integer count = respondentService.createUserRespondentList(new SurveyRespondentCreateUserListReqVO()
                .setSurveyId(survey.getId()).setRoleIds(Collections.singleton(1L)), OWNER_ID);
        // 断言
        assertEquals(0, count);
        assertEquals(0L, respondentMapper.selectCount());
    }

    @Test
    public void testCreateUserRespondentList_removedRepeatedly() {
        // mock 方法
        when(adminUserApi.getUserList(anyCollection())).thenReturn(Collections.singletonList(buildUser(10L, true)));
        // 准备参数
        SurveyRespondentCreateUserListReqVO reqVO = new SurveyRespondentCreateUserListReqVO()
                .setSurveyId(survey.getId()).setUserIds(SetUtils.asSet(10L));

        // 调用，并断言：未提交过的员工移出名单后，可以反复重新加入
        for (int i = 0; i < 3; i++) {
            assertEquals(1, respondentService.createUserRespondentList(reqVO, OWNER_ID));
            SurveyRespondentDO respondent = respondentMapper.selectBySurveyIdAndUserId(survey.getId(), 10L);
            respondentService.deleteRespondentList(survey.getId(), Collections.singletonList(respondent.getId()),
                    OWNER_ID);
            assertNull(respondentMapper.selectBySurveyIdAndUserId(survey.getId(), 10L));
        }
    }

    @Test
    public void testImportRespondentList_auto() {
        // mock 数据：凭证相同的自动登记对象，已提交 1 次
        createExternalRespondent("13800000000", SurveyRespondentSourceEnum.AUTO, 1);

        // 调用
        SurveyRespondentImportRespVO respVO = respondentService.importRespondentList(survey.getId(), false,
                buildImportFile("13800000000"), OWNER_ID);
        // 断言：与普通新增的结果一致，不提示凭证已存在
        assertEquals(1, respVO.getCreateCount());
        assertTrue(respVO.getFailures().isEmpty());
        // 断言：升级为管理员指定，已提交次数保留
        assertEquals(1, respondentMapper.selectCount());
        SurveyRespondentDO respondent = respondentMapper.selectBySurveyIdAndExtKey(survey.getId(), "13800000000");
        assertEquals(SurveyRespondentSourceEnum.ASSIGNED.getSource(), respondent.getSource());
        assertNull(respondent.getExtEmail());
        assertEquals(1, respondent.getSubmitCount());
    }

    @Test
    public void testDeleteRespondentList_downgrade() {
        // mock 数据
        SurveyRespondentDO filled = createRespondent(10L, SurveyRespondentSourceEnum.ASSIGNED, 1);
        SurveyRespondentDO unfilled = createRespondent(11L, SurveyRespondentSourceEnum.ASSIGNED, 0);

        // 调用
        respondentService.deleteRespondentList(survey.getId(), Arrays.asList(filled.getId(), unfilled.getId()),
                OWNER_ID);
        // 断言：已填的降级为自动登记，未填的删除
        SurveyRespondentDO respondent = respondentMapper.selectById(filled.getId());
        assertEquals(SurveyRespondentSourceEnum.AUTO.getSource(), respondent.getSource());
        assertEquals(1, respondent.getSubmitCount());
        assertEquals(String.valueOf(OWNER_ID), respondent.getUpdater());
        assertNull(respondentMapper.selectById(unfilled.getId()));
    }

    @Test
    public void testDeleteRespondentList_invalidAnswer() {
        // mock 数据：唯一的答卷已作废，提交次数已归零
        SurveyRespondentDO respondent = createRespondent(10L, SurveyRespondentSourceEnum.ASSIGNED, 0);
        answerMapper.insert(SurveyTestData.buildAnswer(survey.getId(), SurveyAnswerStatusEnum.INVALID)
                .setRespondentId(respondent.getId()));
        // mock 方法
        when(adminUserApi.getUserList(anyCollection())).thenReturn(Collections.singletonList(buildUser(10L, true)));

        // 调用：移除
        respondentService.deleteRespondentList(survey.getId(), Collections.singletonList(respondent.getId()), OWNER_ID);
        // 断言：仍被答卷引用，保留并降级
        assertEquals(SurveyRespondentSourceEnum.AUTO.getSource(),
                respondentMapper.selectById(respondent.getId()).getSource());

        // 调用：重新加入
        respondentService.createUserRespondentList(new SurveyRespondentCreateUserListReqVO()
                .setSurveyId(survey.getId()).setUserIds(SetUtils.asSet(10L)), OWNER_ID);
        // 断言：沿用原对象，恢复旧答卷时仍能校验限次
        assertEquals(1, respondentMapper.selectCount());
        assertEquals(SurveyRespondentSourceEnum.ASSIGNED.getSource(),
                respondentMapper.selectById(respondent.getId()).getSource());
    }

    @Test
    public void testCreateExternalRespondent_success() {
        // 准备参数
        SurveyRespondentExternalSaveReqVO reqVO = new SurveyRespondentExternalSaveReqVO().setSurveyId(survey.getId())
                .setExtKey(" A001 ").setExtName("张三").setExtEmail("test@example.com");

        // 调用
        Long id = respondentService.createExternalRespondent(reqVO, OWNER_ID);
        // 断言
        SurveyRespondentDO respondent = respondentMapper.selectById(id);
        assertEquals("A001", respondent.getExtKey());
        assertEquals("张三", respondent.getExtName());
        assertEquals(SurveyRespondentSourceEnum.ASSIGNED.getSource(), respondent.getSource());
        assertEquals(0, respondent.getSubmitCount());

        // 调用，并断言异常
        assertServiceException(() -> respondentService.createExternalRespondent(reqVO, OWNER_ID),
                RESPONDENT_KEY_DUPLICATE, "A001");
        assertServiceException(() -> respondentService.createExternalRespondent(reqVO.setExtEmail("abc"), OWNER_ID),
                RESPONDENT_EMAIL_INVALID, "abc");

        // 调用：凭证留空
        id = respondentService.createExternalRespondent(reqVO.setExtKey("").setExtEmail(null), OWNER_ID);
        // 断言：自动生成
        assertEquals(12, respondentMapper.selectById(id).getExtKey().length());
    }

    @Test
    public void testCreateExternalRespondent_removed() {
        // mock 数据：匿名问卷，已提交的对象被移出名单
        survey.setAnonymous(true);
        SurveyRespondentDO respondent = createExternalRespondent("13800000000", SurveyRespondentSourceEnum.ASSIGNED, 1);
        respondentService.deleteRespondentList(survey.getId(), Collections.singletonList(respondent.getId()), OWNER_ID);
        assertEquals(SurveyRespondentSourceEnum.AUTO.getSource(),
                respondentMapper.selectById(respondent.getId()).getSource());

        // 调用：重新加入
        SurveyRespondentExternalSaveReqVO reqVO = buildUpdateReqVO(null, "13800000000");
        Long id = respondentService.createExternalRespondent(reqVO, OWNER_ID);
        // 断言：沿用原对象，已提交次数保留
        assertEquals(respondent.getId(), id);
        assertEquals(1, respondentMapper.selectCount());
        SurveyRespondentDO dbRespondent = respondentMapper.selectById(id);
        assertEquals(SurveyRespondentSourceEnum.ASSIGNED.getSource(), dbRespondent.getSource());
        assertEquals("李四", dbRespondent.getExtName());
        assertEquals(1, dbRespondent.getSubmitCount());

        // 调用，并断言异常：已在名单中的才算重复
        assertServiceException(() -> respondentService.createExternalRespondent(reqVO, OWNER_ID),
                RESPONDENT_KEY_DUPLICATE,
                "13800000000");
    }

    @Test
    public void testCreateExternalRespondent_removedRepeatedly() {
        // 调用，并断言：未提交过的对象移出名单后，可以用相同凭证反复重新加入
        for (int i = 0; i < 3; i++) {
            Long id = respondentService.createExternalRespondent(buildUpdateReqVO(null, "13800000000"), OWNER_ID);
            assertEquals(id, respondentMapper.selectBySurveyIdAndExtKey(survey.getId(), "13800000000").getId());
            respondentService.deleteRespondentList(survey.getId(), Collections.singletonList(id), OWNER_ID);
            assertNull(respondentMapper.selectById(id));
        }
    }

    @Test
    public void testUpdateExternalRespondent_success() {
        // mock 数据：指定且已提交
        SurveyRespondentDO respondent = createExternalRespondent("13800000000", SurveyRespondentSourceEnum.ASSIGNED, 1);
        createExternalRespondent("13800000001", SurveyRespondentSourceEnum.ASSIGNED, 0);

        // 调用：凭证留空，重复提交相同内容
        respondentService.updateExternalRespondent(buildUpdateReqVO(respondent.getId(), null), OWNER_ID);
        respondentService.updateExternalRespondent(buildUpdateReqVO(respondent.getId(), null), OWNER_ID);
        // 断言：凭证沿用原值，邮箱清空，来源与已提交次数保留
        SurveyRespondentDO dbRespondent = respondentMapper.selectById(respondent.getId());
        assertEquals("13800000000", dbRespondent.getExtKey());
        assertEquals("李四", dbRespondent.getExtName());
        assertNull(dbRespondent.getExtEmail());
        assertEquals(SurveyRespondentSourceEnum.ASSIGNED.getSource(), dbRespondent.getSource());
        assertEquals(1, dbRespondent.getSubmitCount());

        // 调用：修改凭证
        respondentService.updateExternalRespondent(buildUpdateReqVO(respondent.getId(), "13800000002"), OWNER_ID);
        // 断言
        assertEquals("13800000002", respondentMapper.selectById(respondent.getId()).getExtKey());

        // 调用，并断言异常：凭证与其它对象重复
        assertServiceException(() -> respondentService.updateExternalRespondent(
                buildUpdateReqVO(respondent.getId(), "13800000001"), OWNER_ID),
                RESPONDENT_KEY_DUPLICATE, "13800000001");
    }

    @Test
    public void testUpdateExternalRespondent_autoVisible() {
        // mock 数据：自动登记且已提交
        SurveyRespondentDO respondent = createExternalRespondent("13800000000", SurveyRespondentSourceEnum.AUTO, 1);

        // 调用：实名问卷
        respondentService.updateExternalRespondent(buildUpdateReqVO(respondent.getId(), "13800000001"), OWNER_ID);
        // 断言：资料已更新，不会升级为管理员指定
        SurveyRespondentDO dbRespondent = respondentMapper.selectById(respondent.getId());
        assertEquals("13800000001", dbRespondent.getExtKey());
        assertEquals("李四", dbRespondent.getExtName());
        assertEquals(SurveyRespondentSourceEnum.AUTO.getSource(), dbRespondent.getSource());
        assertEquals(1, dbRespondent.getSubmitCount());
    }

    @Test
    public void testUpdateExternalRespondent_anonymous() {
        // mock 数据
        SurveyRespondentDO autoRespondent = createExternalRespondent("13800000000", SurveyRespondentSourceEnum.AUTO, 1);
        SurveyRespondentDO assignedRespondent = createExternalRespondent("13800000001",
                SurveyRespondentSourceEnum.ASSIGNED, 1);
        // mock 方法：匿名问卷
        survey.setAnonymous(true);

        // 调用，并断言异常：隐藏的对象按不存在处理
        assertServiceException(() -> respondentService.updateExternalRespondent(
                buildUpdateReqVO(autoRespondent.getId(), null), OWNER_ID), RESPONDENT_NOT_EXISTS);

        // 调用，并断言异常：填写凭证时统一拒绝，依次为与隐藏对象重复、与原值相同、未使用
        for (Long id : Arrays.asList(assignedRespondent.getId(), autoRespondent.getId(), -1L)) {
            for (String extKey : Arrays.asList("13800000000", "13800000001", "13800000002")) {
                assertServiceException(() -> respondentService.updateExternalRespondent(
                        buildUpdateReqVO(id, extKey), OWNER_ID), RESPONDENT_ANONYMOUS_NOT_ALLOWED, "修改凭证");
            }
        }
        // 断言：对象未被修改
        assertExternalRespondentUnchanged(autoRespondent);
        assertExternalRespondentUnchanged(assignedRespondent);

        // 调用：指定的对象仍可编辑
        respondentService.updateExternalRespondent(buildUpdateReqVO(assignedRespondent.getId(), null), OWNER_ID);
        // 断言：资料已更新，凭证不变
        SurveyRespondentDO dbRespondent = respondentMapper.selectById(assignedRespondent.getId());
        assertEquals("李四", dbRespondent.getExtName());
        assertEquals("13800000001", dbRespondent.getExtKey());
    }

    @Test
    public void testUpdateExternalRespondent_extKeyChangedConcurrently() {
        // mock 数据
        SurveyRespondentDO respondent = createExternalRespondent("13800000000", SurveyRespondentSourceEnum.ASSIGNED, 1);
        // mock 方法：读取对象之后、更新之前，凭证被其他人修改
        mockAfterSelect(respondent, () -> respondentMapper.updateById(
                new SurveyRespondentDO().setId(respondent.getId()).setExtKey("CODE0001")));

        // 调用：凭证留空
        respondentService.updateExternalRespondent(buildUpdateReqVO(respondent.getId(), null), OWNER_ID);
        // 断言：资料已更新，没有写回旧凭证
        SurveyRespondentDO dbRespondent = respondentMapper.selectById(respondent.getId());
        assertEquals("李四", dbRespondent.getExtName());
        assertEquals("CODE0001", dbRespondent.getExtKey());
        assertEquals(1, dbRespondent.getSubmitCount());
    }

    @Test
    public void testUpdateExternalRespondent_removedConcurrently() {
        // mock 数据：已提交的移出后降级
        SurveyRespondentDO respondent = createExternalRespondent("13800000000", SurveyRespondentSourceEnum.ASSIGNED, 1);
        // mock 方法：读取对象之后、更新之前，对象被移出名单
        mockRemoveAfterSelect(respondent);

        // 调用：实名问卷，降级后的对象仍可见
        respondentService.updateExternalRespondent(buildUpdateReqVO(respondent.getId(), null), OWNER_ID);
        // 断言：资料已更新，没有被重新激活
        SurveyRespondentDO dbRespondent = respondentMapper.selectById(respondent.getId());
        assertEquals("李四", dbRespondent.getExtName());
        assertEquals(SurveyRespondentSourceEnum.AUTO.getSource(), dbRespondent.getSource());
        assertEquals(1, dbRespondent.getSubmitCount());
    }

    @Test
    public void testUpdateExternalRespondent_deletedConcurrently() {
        // mock 数据
        SurveyRespondentDO respondent = createExternalRespondent("13800000000", SurveyRespondentSourceEnum.ASSIGNED, 0);
        // mock 方法：读取对象之后、更新之前，对象被移出名单
        mockRemoveAfterSelect(respondent);

        // 调用，并断言异常
        assertServiceException(() -> respondentService.updateExternalRespondent(
                buildUpdateReqVO(respondent.getId(), null), OWNER_ID), RESPONDENT_NOT_EXISTS);
        // 断言：对象已删除
        assertNull(respondentMapper.selectById(respondent.getId()));
    }

    @Test
    public void testUpdateExternalRespondent_hiddenConcurrently() {
        // mock 数据
        SurveyRespondentDO respondent = createExternalRespondent("13800000000", SurveyRespondentSourceEnum.ASSIGNED, 1);
        // mock 方法：匿名问卷；读取对象之后、更新之前，对象被移出名单
        survey.setAnonymous(true);
        mockRemoveAfterSelect(respondent);

        // 调用，并断言异常
        assertServiceException(() -> respondentService.updateExternalRespondent(
                buildUpdateReqVO(respondent.getId(), null), OWNER_ID), RESPONDENT_NOT_EXISTS);
        // 断言：已降级，资料未被修改
        assertEquals(SurveyRespondentSourceEnum.AUTO.getSource(),
                respondentMapper.selectById(respondent.getId()).getSource());
        assertExternalRespondentUnchanged(respondent);
    }

    @Test
    public void testGetRespondentPage_anonymous() {
        // mock 数据：10 自动登记，11 指定且已提交
        createRespondent(10L, SurveyRespondentSourceEnum.AUTO, 1);
        createRespondent(11L, SurveyRespondentSourceEnum.ASSIGNED, 1);
        // 准备参数
        SurveyRespondentPageReqVO pageReqVO = new SurveyRespondentPageReqVO().setSurveyId(survey.getId())
                .setType(SurveyRespondentTypeEnum.INTERNAL.getType());

        // 调用，并断言：实名问卷返回全部
        assertEquals(2L, respondentService.getRespondentPage(pageReqVO, OWNER_ID).getTotal());

        // 调用，并断言：匿名问卷不返回自动登记的对象与提交次数
        survey.setAnonymous(true);
        PageResult<SurveyRespondentRespVO> pageResult = respondentService.getRespondentPage(pageReqVO, OWNER_ID);
        assertEquals(1L, pageResult.getTotal());
        assertEquals(11L, pageResult.getList().get(0).getUserId());
        assertNull(pageResult.getList().get(0).getSubmitCount());
        assertNull(pageResult.getList().get(0).getFillStatus());

        // 调用，并断言异常
        assertServiceException(() -> respondentService.getRespondentPage(pageReqVO.setFilled(true), OWNER_ID),
                RESPONDENT_ANONYMOUS_NOT_ALLOWED, "按填写状态筛选");
        assertServiceException(() -> respondentService.getRespondentPage(pageReqVO.setFilled(null)
                        .setFillStatus(SurveyRespondentFillStatusEnum.DRAFT.getStatus()), OWNER_ID),
                RESPONDENT_ANONYMOUS_NOT_ALLOWED, "按填写状态筛选");
    }

    @Test
    public void testGetRespondentPage_fillStatus() {
        // mock 数据：10 至 14 未提交，其中 10、12、14 有暂存草稿；15 已提交，且残留了草稿
        for (long id = 10; id < 15; id++) {
            createRespondent(id, SurveyRespondentSourceEnum.ASSIGNED, 0);
        }
        createRespondent(15L, SurveyRespondentSourceEnum.ASSIGNED, 1);
        for (Long id : Arrays.asList(10L, 12L, 14L, 15L)) {
            saveDraft(SurveyAnswerDraftRedisDAO.buildUserIdentity(id));
        }

        // 调用，并断言：不筛选时返回三种状态，按编号倒序
        PageResult<SurveyRespondentRespVO> pageResult = getFillStatusPage(null, 1, 10);
        assertEquals(6L, pageResult.getTotal());
        assertEquals(Arrays.asList(2, 1, 0, 1, 0, 1), convertList(pageResult.getList(), SurveyRespondentRespVO::getFillStatus));

        // 调用，并断言：暂存中，总数与分页只计算暂存的对象
        assertFillStatusPage(SurveyRespondentFillStatusEnum.DRAFT, 1, 3L, 14L, 12L);
        assertFillStatusPage(SurveyRespondentFillStatusEnum.DRAFT, 2, 3L, 10L);
        assertFillStatusPage(SurveyRespondentFillStatusEnum.DRAFT, 3, 3L);

        // 调用，并断言：未填写、已填写
        assertFillStatusPage(SurveyRespondentFillStatusEnum.UNFILLED, 1, 2L, 13L, 11L);
        assertFillStatusPage(SurveyRespondentFillStatusEnum.FILLED, 1, 1L, 15L);
    }

    @Test
    public void testGetRespondentPage_visited() {
        // mock 数据：10 未访问，11 已访问，12 已访问且有暂存草稿，13 已访问且已提交
        LocalDateTime visitedTime = LocalDateTime.of(2026, 1, 10, 10, 30);
        createRespondent(10L, SurveyRespondentSourceEnum.ASSIGNED, 0);
        for (long id = 11; id < 14; id++) {
            SurveyRespondentDO respondent = createRespondent(id, SurveyRespondentSourceEnum.ASSIGNED, id == 13 ? 1 : 0);
            respondentMapper.updateVisitedTimeById(respondent.getId(), visitedTime);
        }
        saveDraft(SurveyAnswerDraftRedisDAO.buildUserIdentity(12L));

        // 调用，并断言：已提交、暂存中优先于已访问
        List<SurveyRespondentRespVO> list = getFillStatusPage(null, 1, 10).getList();
        assertEquals(Arrays.asList(2, 1, 3, 0), convertList(list, SurveyRespondentRespVO::getFillStatus));
        assertEquals(visitedTime, list.get(2).getVisitedTime());
        assertNull(list.get(3).getVisitedTime());

        // 调用，并断言：按状态筛选
        assertFillStatusPage(SurveyRespondentFillStatusEnum.VISITED, 1, 1L, 11L);
        assertFillStatusPage(SurveyRespondentFillStatusEnum.UNFILLED, 1, 1L, 10L);
        assertFillStatusPage(SurveyRespondentFillStatusEnum.DRAFT, 1, 1L, 12L);
        assertFillStatusPage(SurveyRespondentFillStatusEnum.FILLED, 1, 1L, 13L);

        // 调用，并断言：匿名问卷不返回首次访问时间
        survey.setAnonymous(true);
        getFillStatusPage(null, 1, 10).getList().forEach(respondent -> assertNull(respondent.getVisitedTime()));
    }

    @Test
    public void testUpdateRespondentVisited() {
        // mock 数据
        Long id = createRespondent(10L, SurveyRespondentSourceEnum.ASSIGNED, 0).getId();
        LocalDateTime updateTime = LocalDateTime.of(2026, 1, 10, 10, 30);
        respondentMapper.update(new LambdaUpdateWrapper<SurveyRespondentDO>()
                .set(SurveyRespondentDO::getUpdateTime, updateTime).eq(SurveyRespondentDO::getId, id));

        // 调用：匿名问卷、没有识别到填报对象
        survey.setAnonymous(true);
        respondentService.updateRespondentVisited(survey, respondentMapper.selectById(id));
        survey.setAnonymous(false);
        respondentService.updateRespondentVisited(survey, null);
        // 断言：不记录
        assertNull(respondentMapper.selectById(id).getVisitedTime());

        // 调用：首次访问
        SurveyRespondentDO respondent = respondentMapper.selectById(id);
        respondentService.updateRespondentVisited(survey, respondent);
        // 断言：不更新修改时间
        SurveyRespondentDO dbRespondent = respondentMapper.selectById(id);
        assertNotNull(dbRespondent.getVisitedTime());
        assertEquals(updateTime, dbRespondent.getUpdateTime());

        // 调用：并发时读取到的是旧数据，重复记录
        assertEquals(0, respondentMapper.updateVisitedTimeById(id, LocalDateTime.now().plusDays(1)));
        respondentService.updateRespondentVisited(survey, respondent);
        // 断言：只记录首次
        assertEquals(dbRespondent.getVisitedTime(), respondentMapper.selectById(id).getVisitedTime());
    }

    @Test
    public void testGetRespondentPage_fillStatusExternal() {
        // mock 数据：两个外部对象，只有第一个有暂存草稿
        SurveyRespondentDO draftRespondent = createRespondent("A001", "张三", 0);
        SurveyRespondentDO unfilledRespondent = createRespondent("A002", "张四", 0);
        saveDraft(SurveyAnswerDraftRedisDAO.buildRespondentIdentity(draftRespondent.getId()));
        // 准备参数
        SurveyRespondentPageReqVO pageReqVO = new SurveyRespondentPageReqVO().setSurveyId(survey.getId())
                .setType(SurveyRespondentTypeEnum.EXTERNAL.getType()).setKeyword("张");

        // 调用，并断言：与关键字同时生效
        assertEquals(Collections.singletonList(draftRespondent.getId()), convertList(respondentService.getRespondentPage(
                pageReqVO.setFillStatus(SurveyRespondentFillStatusEnum.DRAFT.getStatus()), OWNER_ID).getList(),
                SurveyRespondentRespVO::getId));
        assertEquals(Collections.singletonList(unfilledRespondent.getId()), convertList(respondentService.getRespondentPage(
                pageReqVO.setFillStatus(SurveyRespondentFillStatusEnum.UNFILLED.getStatus()), OWNER_ID).getList(),
                SurveyRespondentRespVO::getId));

        // 调用，并断言：导出使用相同的筛选条件，不分页
        SurveyRespondentSheetRespBO sheet = respondentService.getExportSheet(
                pageReqVO.setFillStatus(SurveyRespondentFillStatusEnum.DRAFT.getStatus()), OWNER_ID);
        assertEquals(1, sheet.getRows().size());
        assertEquals("A001", sheet.getRows().get(0).get(0));
    }

    @Test
    public void testGetRespondentPage_filled() {
        // mock 数据：10 自动登记且已提交，11 指定且已提交，12 指定未提交
        createRespondent(10L, SurveyRespondentSourceEnum.AUTO, 1);
        SurveyRespondentDO filledRespondent = createRespondent(11L, SurveyRespondentSourceEnum.ASSIGNED, 0);
        respondentMapper.updateSubmitCountIncr(filledRespondent.getId(), null, null, LocalDateTime.now());
        createRespondent(12L, SurveyRespondentSourceEnum.ASSIGNED, 0);
        // 准备参数
        SurveyRespondentPageReqVO pageReqVO = new SurveyRespondentPageReqVO().setSurveyId(survey.getId())
                .setType(SurveyRespondentTypeEnum.INTERNAL.getType());

        // 调用
        PageResult<SurveyRespondentRespVO> pageResult = respondentService.getRespondentPage(
                pageReqVO.setFilled(true), OWNER_ID);
        // 断言：返回自动登记的对象、提交次数与时间
        assertEquals(2L, pageResult.getTotal());
        assertEquals(Arrays.asList(1, 1), convertList(pageResult.getList(), SurveyRespondentRespVO::getSubmitCount));
        assertTrue(pageResult.getList().stream().anyMatch(respondent -> respondent.getLastSubmitTime() != null));
        // 断言：只要求只读权限
        verify(permissionService).validateSurveyReadable(survey.getId(), OWNER_ID);
    }

    @Test
    public void testEnsureRespondentExists_notExists() {
        // 调用
        SurveyRespondentDO respondent = respondentService.ensureRespondentExists(survey, 10L);
        // 断言：自动登记
        SurveyRespondentDO dbRespondent = respondentMapper.selectById(respondent.getId());
        assertEquals(10L, dbRespondent.getUserId());
        assertEquals(SurveyRespondentSourceEnum.AUTO.getSource(), dbRespondent.getSource());
        assertEquals(0, dbRespondent.getSubmitCount());
    }

    @Test
    public void testEnsureRespondentExists_exists() {
        // mock 数据
        SurveyRespondentDO respondent = createRespondent(10L, SurveyRespondentSourceEnum.ASSIGNED, 1);

        // 调用，并断言：已登记的直接返回，不改变来源
        SurveyRespondentDO dbRespondent = respondentService.ensureRespondentExists(survey, 10L);
        assertEquals(respondent.getId(), dbRespondent.getId());
        assertEquals(SurveyRespondentSourceEnum.ASSIGNED.getSource(), dbRespondent.getSource());
        assertEquals(1, respondentMapper.selectCount());
    }

    @Test
    public void testSaveWechatRespondent() {
        // 调用：首次填写
        Long id = respondentService.saveWechatRespondent(survey.getId(), "openid", "芋艿");
        // 断言
        SurveyRespondentDO respondent = respondentMapper.selectById(id);
        assertEquals("wx:openid", respondent.getExtKey());
        assertEquals("芋艿", respondent.getExtName());
        assertEquals(SurveyRespondentTypeEnum.WECHAT.getType(), respondent.getType());
        assertEquals(SurveyRespondentSourceEnum.AUTO.getSource(), respondent.getSource());
        assertEquals(0, respondent.getSubmitCount());

        // 调用，并断言：没有获取到昵称时保留原值，昵称过长时截断
        assertEquals(id, respondentService.saveWechatRespondent(survey.getId(), "openid", null));
        assertEquals("芋艿", respondentMapper.selectById(id).getExtName());
        assertEquals(id, respondentService.saveWechatRespondent(survey.getId(), "openid", StrUtil.repeat('a', 65)));
        assertEquals(StrUtil.repeat('a', 64), respondentMapper.selectById(id).getExtName());
        assertEquals(1, respondentMapper.selectCount());
    }

    @Test
    public void testSaveWechatRespondent_history() {
        // mock 数据：历史数据的类型为外部白名单，已提交 2 次
        SurveyRespondentDO respondent = createExternalRespondent("wx:openid", SurveyRespondentSourceEnum.AUTO, 2);

        // 调用：没有获取到昵称
        Long id = respondentService.saveWechatRespondent(survey.getId(), "openid", null);
        // 断言：沿用原对象，只修正类型
        assertEquals(respondent.getId(), id);
        assertEquals(1, respondentMapper.selectCount());
        SurveyRespondentDO dbRespondent = respondentMapper.selectById(id);
        assertEquals(SurveyRespondentTypeEnum.WECHAT.getType(), dbRespondent.getType());
        assertEquals("张三", dbRespondent.getExtName());
        assertEquals(2, dbRespondent.getSubmitCount());
    }

    @Test
    public void testGetRespondentPage_wechatIsolated() {
        // mock 数据：白名单对象、微信用户、历史的微信用户
        SurveyRespondentDO respondent = createExternalRespondent("A001", SurveyRespondentSourceEnum.ASSIGNED, 1);
        respondentService.saveWechatRespondent(survey.getId(), "openid", "芋艿");
        createExternalRespondent("wx:openid2", SurveyRespondentSourceEnum.AUTO, 1);
        // 准备参数
        SurveyRespondentPageReqVO pageReqVO = new SurveyRespondentPageReqVO().setSurveyId(survey.getId())
                .setType(SurveyRespondentTypeEnum.EXTERNAL.getType());

        // 调用，并断言：分页、导出都只有白名单对象
        PageResult<SurveyRespondentRespVO> pageResult = respondentService.getRespondentPage(pageReqVO, OWNER_ID);
        assertEquals(1L, pageResult.getTotal());
        assertEquals(respondent.getId(), pageResult.getList().get(0).getId());
        SurveyRespondentSheetRespBO sheet = respondentService.getExportSheet(pageReqVO, OWNER_ID);
        assertEquals(Collections.singletonList("A001"), convertList(sheet.getRows(), row -> row.get(0)));

        // 调用，并断言异常：不支持查询微信用户
        pageReqVO.setType(SurveyRespondentTypeEnum.WECHAT.getType());
        assertServiceException(() -> respondentService.getRespondentPage(pageReqVO, OWNER_ID),
                RESPONDENT_TYPE_NOT_SUPPORTED);
        assertServiceException(() -> respondentService.getExportSheet(pageReqVO, OWNER_ID),
                RESPONDENT_TYPE_NOT_SUPPORTED);
    }

    @Test
    public void testUpdateAndDeleteRespondent_wechatIsolated() {
        // mock 数据：微信用户、历史的微信用户，都没有答卷
        Long id = respondentService.saveWechatRespondent(survey.getId(), "openid", "芋艿");
        Long historyId = createExternalRespondent("wx:openid2", SurveyRespondentSourceEnum.AUTO, 0).getId();

        // 调用，并断言异常：不能编辑
        assertServiceException(() -> respondentService.updateExternalRespondent(buildUpdateReqVO(id, "A001"), OWNER_ID),
                RESPONDENT_NOT_EXISTS);
        assertServiceException(() -> respondentService.updateExternalRespondent(buildUpdateReqVO(historyId, "A001"), OWNER_ID),
                RESPONDENT_NOT_EXISTS);

        // 调用：移出名单
        respondentService.deleteRespondentList(survey.getId(), Arrays.asList(id, historyId), OWNER_ID);
        // 断言：不会被删除
        assertEquals(2, respondentMapper.selectCount());
        assertEquals("芋艿", respondentMapper.selectById(id).getExtName());
    }

    @Test
    public void testCreateExternalRespondent_wechatKey() {
        // 调用，并断言异常：不能使用微信用户的凭证前缀
        assertServiceException(() -> respondentService.createExternalRespondent(
                buildUpdateReqVO(null, " wx:openid"), OWNER_ID), RESPONDENT_KEY_INVALID, "不能以 wx: 开头");

        // 调用：导入
        SurveyRespondentImportRespVO respVO = respondentService.importRespondentList(survey.getId(), true,
                buildImportFile("wx:openid"), OWNER_ID);
        // 断言
        assertEquals(0, respVO.getCreateCount());
        assertEquals(1, respVO.getFailures().size());
        assertEquals("凭证格式不正确：不能以 wx: 开头", respVO.getFailures().get(0).getMessage());
        assertEquals(0L, respondentMapper.selectCount());
    }

    @Test
    public void testGetRespondentDisplayNameMap() {
        // mock 数据：白名单对象、没有姓名的白名单对象、微信用户、没有昵称的微信用户、员工
        Long externalId = createRespondent("A001", "张三", 1).getId();
        Long unnamedId = createRespondent("13800000000", null, 1).getId();
        Long wechatId = respondentService.saveWechatRespondent(survey.getId(), "openid", "芋艿");
        Long unnamedWechatId = respondentService.saveWechatRespondent(survey.getId(), "openid2", null);
        Long userRespondentId = createRespondent(10L, SurveyRespondentSourceEnum.ASSIGNED, 1).getId();

        // 调用，并断言：没有姓名的白名单对象展示打码后的凭证，微信用户不展示 openid
        assertEquals(MapUtil.builder(externalId, "张三").put(unnamedId, "13****00").put(wechatId, "芋艿").build(),
                respondentService.getRespondentDisplayNameMap(
                        Arrays.asList(externalId, unnamedId, wechatId, unnamedWechatId, userRespondentId)));
        assertTrue(respondentService.getRespondentDisplayNameMap(Collections.emptySet()).isEmpty());
    }

    @Test
    public void testGetWechatOpenidMap() {
        // mock 数据：白名单对象、微信用户、类型为白名单的历史微信用户、员工
        Long externalId = createRespondent("A001", "张三", 1).getId();
        Long wechatId = respondentService.saveWechatRespondent(survey.getId(), "openid", "芋艿");
        Long oldWechatId = createRespondent("wx:old", null, 1).getId();
        Long userRespondentId = createRespondent(10L, SurveyRespondentSourceEnum.ASSIGNED, 1).getId();

        // 调用，并断言：只返回微信用户，并去掉前缀
        assertEquals(MapUtil.builder(wechatId, "openid").put(oldWechatId, "old").build(), respondentService.getWechatOpenidMap(
                Arrays.asList(externalId, wechatId, oldWechatId, userRespondentId)));
        assertTrue(respondentService.getWechatOpenidMap(Collections.emptySet()).isEmpty());
    }

    @Test
    public void testGetUnfilledUser() {
        // mock 数据：10 已填，11 未填，12 自动登记
        createRespondent(10L, SurveyRespondentSourceEnum.ASSIGNED, 1);
        createRespondent(11L, SurveyRespondentSourceEnum.ASSIGNED, 0);
        createRespondent(12L, SurveyRespondentSourceEnum.AUTO, 0);
        // mock 方法
        List<AdminUserRespDTO> users = Arrays.asList(buildUser(10L, true), buildUser(11L, true));
        when(adminUserApi.getUserList(anyCollection())).thenReturn(users);
        when(adminUserApi.getUserListByStatus(any())).thenReturn(Arrays.asList(buildUser(10L, true),
                buildUser(11L, true), buildUser(12L, true)));

        // 调用：指定名单
        SurveyUnfilledUserRespBO unfilledUser = respondentService.getUnfilledUser(
                survey.setRespondentScope(SurveyRespondentScopeEnum.SPECIFIED.getScope()));
        // 断言
        assertEquals(Collections.singletonList(11L), convertList(unfilledUser.getUsers(), AdminUserRespDTO::getId));

        // 调用：全员可填
        unfilledUser = respondentService.getUnfilledUser(
                survey.setRespondentScope(SurveyRespondentScopeEnum.ALL.getScope()));
        // 断言
        assertEquals(Arrays.asList(11L, 12L), convertList(unfilledUser.getUsers(), AdminUserRespDTO::getId));
    }

    @Test
    public void testGetImportTemplate() {
        assertEquals(HEADS, convertList(respondentService.getImportTemplate(survey.getId(), OWNER_ID).getHeads(),
                head -> head.get(0)));
    }

    @Test
    public void testImportRespondentList() {
        // mock 数据：已填 1 次
        SurveyRespondentDO exist = createRespondent("13800000000", "旧姓名", 1);
        // 准备参数
        MockMultipartFile file = buildFile(HEADS,
                Arrays.asList(" 13800000000 ", "张三", ""),
                Arrays.asList("", "李四", "li@iocoder.cn"),
                Arrays.asList("A001", "王五", "abc"),
                Arrays.asList("A002", StrUtil.repeat('赵', 51), ""),
                Arrays.asList("13800000000", "", ""));

        // 调用：更新已有
        SurveyRespondentImportRespVO respVO = respondentService.importRespondentList(survey.getId(), true,
                file, OWNER_ID);
        // 断言：失败的行按 Excel 行号报错
        assertEquals(1, respVO.getCreateCount());
        assertEquals(1, respVO.getUpdateCount());
        assertEquals(0, respVO.getSkipCount());
        assertEquals(Arrays.asList(4, 5, 6),
                convertList(respVO.getFailures(), SurveyRespondentImportRespVO.Failure::getRow));
        assertEquals("凭证已存在：13800000000", respVO.getFailures().get(2).getMessage());
        // 断言：更新不影响已提交次数
        SurveyRespondentDO respondent = respondentMapper.selectById(exist.getId());
        assertEquals("张三", respondent.getExtName());
        assertEquals(1, respondent.getSubmitCount());
        // 断言：自动生成凭证
        SurveyRespondentDO codeRespondent = respondentMapper.selectOne(SurveyRespondentDO::getExtName, "李四");
        assertEquals(12, codeRespondent.getExtKey().length());

        // 调用：跳过已有
        respVO = respondentService.importRespondentList(survey.getId(), false,
                buildFile(HEADS, Arrays.asList("13800000000", "王五", "")), OWNER_ID);
        // 断言
        assertEquals(1, respVO.getSkipCount());
        assertEquals("张三", respondentMapper.selectById(exist.getId()).getExtName());
    }

    @Test
    public void testImportRespondentList_upgradeAuto() {
        // mock 数据：已提交过，后被移出名单
        SurveyRespondentDO exist = createRespondent("13800000000", "旧姓名", 1);
        respondentMapper.updateById(new SurveyRespondentDO().setId(exist.getId())
                .setSource(SurveyRespondentSourceEnum.AUTO.getSource()));

        // 调用
        SurveyRespondentImportRespVO respVO = respondentService.importRespondentList(survey.getId(), false,
                buildFile(HEADS, Arrays.asList("13800000000", "张三", "")), OWNER_ID);
        // 断言：按新增处理，恢复资格并保留已提交次数
        assertEquals(1, respVO.getCreateCount());
        assertEquals(0, respVO.getSkipCount());
        SurveyRespondentDO respondent = respondentMapper.selectById(exist.getId());
        assertEquals(SurveyRespondentSourceEnum.ASSIGNED.getSource(), respondent.getSource());
        assertEquals("张三", respondent.getExtName());
        assertEquals(1, respondent.getSubmitCount());
    }

    @Test
    public void testImportRespondentList_invalid() {
        // 调用，并断言异常
        assertServiceException(() -> respondentService.importRespondentList(survey.getId(), true,
                buildFile(HEADS), OWNER_ID), RESPONDENT_IMPORT_EMPTY);
        assertServiceException(() -> respondentService.importRespondentList(survey.getId(), true,
                buildFile(Arrays.asList("姓名", "凭证"), Arrays.asList("张三", "13800000000")), OWNER_ID),
                IMPORT_FILE_INVALID, "表头与模板不一致");
    }

    @Test
    public void testGetExportSheet() {
        // mock 数据
        createRespondent("13800000000", "张三", 1);
        // 准备参数
        SurveyRespondentPageReqVO reqVO = new SurveyRespondentPageReqVO().setSurveyId(survey.getId())
                .setType(SurveyRespondentTypeEnum.EXTERNAL.getType());

        // 调用
        SurveyRespondentSheetRespBO sheet = respondentService.getExportSheet(reqVO, OWNER_ID);
        // 断言
        verify(permissionService).validateSurveyWritable(survey.getId(), OWNER_ID);
        assertEquals(Collections.singletonList(Arrays.<Object>asList("13800000000", "张三", "", 1, "")),
                sheet.getRows());

        // 调用：匿名问卷不导出填写情况
        survey.setAnonymous(true);
        respondentMapper.updateById(new SurveyRespondentDO().setId(createRespondent("13800000001", "李四", 1).getId())
                .setSource(SurveyRespondentSourceEnum.AUTO.getSource()));
        sheet = respondentService.getExportSheet(reqVO, OWNER_ID);
        // 断言
        assertEquals(Collections.singletonList(Arrays.<Object>asList("13800000000", "张三", "")),
                sheet.getRows());

        // 调用，并断言异常
        assertServiceException(() -> respondentService.getExportSheet(reqVO.setFilled(true), OWNER_ID),
                RESPONDENT_ANONYMOUS_NOT_ALLOWED, "按填写状态筛选");
    }

    @Test
    public void testSendMailInvite_manual() {
        // mock 方法：第一封发送失败
        when(mailSendApi.sendSingleMailToAdmin(any())).thenThrow(new IllegalStateException("发送失败")).thenReturn(1L);

        // 调用
        SurveyMailSubmitRespVO respVO = respondentService.sendMailInvite(buildInviteReqVO(RANGE_MANUAL,
                "a@iocoder.cn", " A@iocoder.cn ", "", "b@iocoder.cn"), OWNER_ID);
        // 断言：去重后逐人单发，互不影响
        assertEquals(new SurveyMailSubmitRespVO(2, 0), respVO);
        List<MailSendSingleToUserReqDTO> reqDTOs = getMailList(2);
        assertEquals(Arrays.asList(Collections.singletonList("a@iocoder.cn"), Collections.singletonList("b@iocoder.cn")),
                convertList(reqDTOs, MailSendSingleToUserReqDTO::getToMails));
        assertEquals("发布版标题", reqDTOs.get(0).getTemplateParams().get("title"));
        assertEquals("https://www.iocoder.cn/survey/share/Ab12Cd34?ch=mail", reqDTOs.get(0).getTemplateParams().get("url"));
    }

    @Test
    public void testSendMailInvite_internalUnfilled() {
        // mock 方法
        mockUnfilledUser();
        // mock 数据
        survey.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode());

        // 调用
        SurveyMailSubmitRespVO respVO = respondentService.sendMailInvite(buildInviteReqVO(RANGE_INTERNAL_UNFILLED), OWNER_ID);
        // 断言：没有邮箱的跳过
        assertEquals(new SurveyMailSubmitRespVO(2, 1), respVO);
        assertEquals("用户10", getMailList(2).get(0).getTemplateParams().get("name"));

        // 调用，并断言异常：手工邮箱无法对应到员工
        assertServiceException(() -> respondentService.sendMailInvite(
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn"), OWNER_ID), MAIL_INVITE_INTERNAL_MANUAL);
    }

    @Test
    public void testSendMailInvite_whitelist() {
        // mock 方法
        survey.setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode());
        when(versionService.getPublishedTitle(any())).thenReturn(StrUtil.repeat('问', 200));
        doReturn(Arrays.asList(
                new SurveyRespondentDO().setExtKey("CODE1").setExtEmail("a@iocoder.cn")
                        .setExtName(StrUtil.repeat('张', 50)),
                new SurveyRespondentDO().setExtKey("CODE2")))
                .when(respondentService).getUnfilledExternalRespondentList(eq(survey.getId()));

        // 调用
        SurveyMailSubmitRespVO respVO = respondentService.sendMailInvite(buildInviteReqVO(RANGE_WHITELIST_UNFILLED), OWNER_ID);
        // 断言：没有邮箱的跳过，地址带上本人的凭证
        assertEquals(new SurveyMailSubmitRespVO(1, 1), respVO);
        MailSendSingleToUserReqDTO reqDTO = getMailList(1).get(0);
        assertEquals("https://www.iocoder.cn/survey/share/Ab12Cd34?ch=mail&k=CODE1", reqDTO.getTemplateParams().get("url"));
        // 断言：标题与姓名都很长时，模板参数不超过邮件日志的字段长度
        assertTrue(JsonUtils.toJsonString(reqDTO.getTemplateParams()).length() <= 255);
    }

    @Test
    public void testSendMailInvite_whitelistManual() {
        // mock 方法：名单中只有 1 个未填写的对象
        survey.setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode()).setAnonymous(false);
        doReturn(Collections.singletonList(
                new SurveyRespondentDO().setExtKey("CODE1").setExtEmail("A@iocoder.cn").setExtName("张三")))
                .when(respondentService).getUnfilledExternalRespondentList(eq(survey.getId()));

        // 调用，并断言异常：包含名单外的邮箱时整体拒绝
        assertServiceException(() -> respondentService.sendMailInvite(
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn", "c@iocoder.cn"), OWNER_ID),
                MAIL_INVITE_NOT_IN_LIST, "c@iocoder.cn");
        // 断言：没有发出邮件
        verifyNoInteractions(mailSendApi);

        // 调用：名单内的邮箱，不区分大小写
        respondentService.sendMailInvite(buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn"), OWNER_ID);
        // 断言：使用名单对象自己的填报地址
        MailSendSingleToUserReqDTO reqDTO = getMailList(1).get(0);
        assertEquals(Collections.singletonList("A@iocoder.cn"), reqDTO.getToMails());
        assertEquals("https://www.iocoder.cn/survey/share/Ab12Cd34?ch=mail&k=CODE1", reqDTO.getTemplateParams().get("url"));
    }

    @Test
    public void testSendMailInvite_whitelistManualAnonymous() {
        // mock 数据
        survey.setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode()).setAnonymous(true);

        // 调用，并断言异常：不能借邮箱校验试探谁填写过
        assertServiceException(() -> respondentService.sendMailInvite(
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn"), OWNER_ID), RESPONDENT_ANONYMOUS_NOT_ALLOWED, "手工填写邮箱");
        // 断言：没有发出邮件
        verifyNoInteractions(mailSendApi);
    }

    @Test
    public void testSendMailInvite_invalid() {
        // 调用，并断言异常
        assertServiceException(() -> respondentService.sendMailInvite(buildInviteReqVO(RANGE_MANUAL, "abc"), OWNER_ID),
                MAIL_INVITE_ADDRESS_INVALID, "abc");
        assertServiceException(() -> respondentService.sendMailInvite(
                buildInviteReqVO(RANGE_INTERNAL_UNFILLED), OWNER_ID),
                MAIL_INVITE_EMPTY);

        // 调用，并断言异常：名额已满
        when(optionQuotaService.isCollectStopped(any(), any())).thenReturn(true);
        assertServiceException(() -> respondentService.sendMailInvite(
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn"), OWNER_ID), SHARE_NOT_OPEN, "问卷名额已满");

        // 调用，并断言异常：已暂停、未发布
        survey.setStatus(SurveyStatusEnum.PAUSED.getStatus());
        assertServiceException(() -> respondentService.sendMailInvite(
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn"), OWNER_ID), SURVEY_STATUS_ERROR);
        survey.setVersion(null);
        assertServiceException(() -> respondentService.sendMailInvite(
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn"), OWNER_ID), SURVEY_NOT_PUBLISHED);
        // 断言：没有发出邮件
        verifyNoInteractions(mailSendApi);
    }

    @Test
    public void testSendMailInvite_noPermission() {
        // mock 方法：没有读写权限
        when(permissionService.validateSurveyWritable(any(), any()))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> respondentService.sendMailInvite(
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn"), OWNER_ID), SURVEY_NO_PERMISSION);
        assertServiceException(() -> respondentService.sendMailInvite(
                buildInviteReqVO(RANGE_INTERNAL_UNFILLED), OWNER_ID),
                SURVEY_NO_PERMISSION);
        // 断言：没有查询名单，也没有发送
        verify(respondentService, never()).getUnfilledUser(any());
        verifyNoInteractions(mailSendApi);
    }

    @Test
    public void testGetUnfilledCount() {
        // mock 方法
        mockUnfilledUser();
        // mock 数据
        survey.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setAnonymous(false);

        // 调用
        SurveyRespondentUnfilledCountRespVO respVO = respondentService.getUnfilledCount(survey.getId(), OWNER_ID);
        // 断言
        assertEquals(new SurveyRespondentUnfilledCountRespVO().setRespondentCount(5)
                .setFilledCount(2).setUnfilledCount(3)
                .setNoMailCount(1).setAnonymous(false), respVO);

        // 调用，并断言：公开问卷没有内部对象
        survey.setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode());
        assertEquals(0, respondentService.getUnfilledCount(survey.getId(), OWNER_ID).getRespondentCount());
    }

    @Test
    public void testRemindUnfilled_success() {
        // mock 方法
        mockUnfilledUser();
        // mock 数据
        survey.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode())
                .setEndTime(LocalDateTime.of(2099, 12, 31, 18, 0));
        // mock 方法：站内信第 1 条失败，不影响其它人与邮件
        when(notifyMessageSendApi.sendSingleMessageToAdmin(any())).thenThrow(new IllegalStateException("模板不存在"))
                .thenReturn(1L);

        // 调用
        SurveyMailSubmitRespVO respVO = respondentService.remindUnfilled(buildRemindReqVO(CHANNEL_NOTIFY, CHANNEL_MAIL), OWNER_ID);
        // 断言：站内信发给所有人，邮件只发给有邮箱的
        assertEquals(new SurveyMailSubmitRespVO(3, 0), respVO);
        verify(notifyMessageSendApi, times(3)).sendSingleMessageToAdmin(any());
        Map<String, Object> templateParams = getMailList(2).get(0).getTemplateParams();
        assertEquals("发布版标题", templateParams.get("title"));
        assertEquals("2099-12-31 18:00", templateParams.get("endTime"));
    }

    @Test
    public void testRemindUnfilled_onlyMail() {
        // mock 方法
        mockUnfilledUser();
        // mock 数据
        survey.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode());

        // 调用，并断言：没有邮箱的跳过
        assertEquals(new SurveyMailSubmitRespVO(2, 1),
                respondentService.remindUnfilled(buildRemindReqVO(CHANNEL_MAIL), OWNER_ID));
        // 断言：只发送邮件
        verify(mailSendApi, times(2)).sendSingleMailToAdmin(any());
        verifyNoInteractions(notifyMessageSendApi);
    }

    @Test
    public void testRemindUnfilled_invalid() {
        // 调用，并断言异常：公开问卷没有内部对象
        assertServiceException(() -> respondentService.remindUnfilled(buildRemindReqVO(CHANNEL_NOTIFY), OWNER_ID),
                RESPONDENT_REMIND_EMPTY);

        // 调用，并断言异常：未在收集中
        survey.setStatus(SurveyStatusEnum.PAUSED.getStatus());
        assertServiceException(() -> respondentService.remindUnfilled(buildRemindReqVO(CHANNEL_NOTIFY), OWNER_ID),
                SURVEY_STATUS_ERROR);
        // 断言：没有发送
        verifyNoInteractions(mailSendApi, notifyMessageSendApi);
    }

    @Test
    public void testRemindUnfilled_noPermission() {
        // mock 方法：没有读写权限
        when(permissionService.validateSurveyWritable(any(), any()))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> respondentService.getUnfilledCount(survey.getId(), OWNER_ID),
                SURVEY_NO_PERMISSION);
        assertServiceException(() -> respondentService.remindUnfilled(buildRemindReqVO(CHANNEL_NOTIFY), OWNER_ID),
                SURVEY_NO_PERMISSION);
        // 断言：没有查询未填员工，也没有发送
        verify(respondentService, never()).getUnfilledUser(any());
        verifyNoInteractions(mailSendApi, notifyMessageSendApi);
    }

    private void saveDraft(String identity) {
        answerDraftRedisDAO.save(survey.getId(), identity, new SurveyAnswerDraftRedisDAO.DraftData().setVersion(1));
    }

    private PageResult<SurveyRespondentRespVO> getFillStatusPage(Integer fillStatus, Integer pageNo, Integer pageSize) {
        SurveyRespondentPageReqVO pageReqVO = new SurveyRespondentPageReqVO().setSurveyId(survey.getId())
                .setType(SurveyRespondentTypeEnum.INTERNAL.getType()).setFillStatus(fillStatus);
        pageReqVO.setPageNo(pageNo);
        pageReqVO.setPageSize(pageSize);
        return respondentService.getRespondentPage(pageReqVO, OWNER_ID);
    }

    /**
     * 按每页 2 条查询指定填写状态的内部名单，断言总数、员工与状态
     */
    private void assertFillStatusPage(SurveyRespondentFillStatusEnum fillStatus, Integer pageNo, Long total, Long... userIds) {
        PageResult<SurveyRespondentRespVO> pageResult = getFillStatusPage(fillStatus.getStatus(), pageNo, 2);
        assertEquals(total, pageResult.getTotal());
        assertEquals(Arrays.asList(userIds), convertList(pageResult.getList(), SurveyRespondentRespVO::getUserId));
        pageResult.getList().forEach(respondent -> assertEquals(fillStatus.getStatus(), respondent.getFillStatus()));
    }

    private SurveyRespondentDO createRespondent(Long userId, SurveyRespondentSourceEnum source, int submitCount) {
        SurveyRespondentDO respondent = new SurveyRespondentDO().setSurveyId(survey.getId())
                .setType(SurveyRespondentTypeEnum.INTERNAL.getType()).setSource(source.getSource()).setUserId(userId)
                .setSubmitCount(submitCount);
        respondentMapper.insert(respondent);
        return respondent;
    }

    private SurveyRespondentDO createExternalRespondent(String extKey, SurveyRespondentSourceEnum source,
                                                            int submitCount) {
        SurveyRespondentDO respondent = new SurveyRespondentDO().setSurveyId(survey.getId())
                .setType(SurveyRespondentTypeEnum.EXTERNAL.getType()).setSource(source.getSource())
                .setExtKey(extKey).setExtName("张三")
                .setExtEmail("test@example.com").setSubmitCount(submitCount);
        respondentMapper.insert(respondent);
        return respondent;
    }

    private SurveyRespondentExternalSaveReqVO buildUpdateReqVO(Long id, String extKey) {
        return new SurveyRespondentExternalSaveReqVO().setId(id).setSurveyId(survey.getId())
                .setExtKey(extKey).setExtName("李四");
    }

    private static MockMultipartFile buildImportFile(String extKey) {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        FesodSheet.write(outputStream).sheet().doWrite(Arrays.asList(
                Arrays.asList("凭证（留空时自动生成）", "姓名", "邮箱"), Arrays.asList(extKey, "张三", "")));
        return new MockMultipartFile("file", outputStream.toByteArray());
    }

    /**
     * 模拟并发移出名单：编辑时读取对象之后、更新之前移出
     */
    private void mockRemoveAfterSelect(SurveyRespondentDO respondent) {
        mockAfterSelect(respondent, () -> respondentService.deleteRespondentList(survey.getId(),
                Collections.singletonList(respondent.getId()), OWNER_ID));
    }

    /**
     * 在 Service 首次读取对象之后执行动作；包装真实 Mapper，读写仍落在测试数据库
     */
    private void mockAfterSelect(SurveyRespondentDO respondent, Runnable action) {
        SurveyRespondentMapper mapper = mock(SurveyRespondentMapper.class, delegatesTo(respondentMapper));
        doAnswer(invocation -> {
            SurveyRespondentDO dbRespondent = respondentMapper.selectById(respondent.getId());
            ReflectionTestUtils.setField(respondentService, "respondentMapper", respondentMapper);
            action.run();
            return dbRespondent;
        }).when(mapper).selectById(eq(respondent.getId()));
        ReflectionTestUtils.setField(respondentService, "respondentMapper", mapper);
    }

    private void assertExternalRespondentUnchanged(SurveyRespondentDO respondent) {
        SurveyRespondentDO dbRespondent = respondentMapper.selectById(respondent.getId());
        assertEquals(respondent.getExtKey(), dbRespondent.getExtKey());
        assertEquals(respondent.getExtName(), dbRespondent.getExtName());
        assertEquals(respondent.getExtEmail(), dbRespondent.getExtEmail());
        assertEquals(respondent.getSubmitCount(), dbRespondent.getSubmitCount());
    }

    private static AdminUserRespDTO buildUser(Long id, boolean enabled) {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(id);
        user.setStatus(enabled ? CommonStatusEnum.ENABLE.getStatus() : CommonStatusEnum.DISABLE.getStatus());
        return user;
    }

    private SurveyRespondentDO createRespondent(String extKey, String name, int submitCount) {
        SurveyRespondentDO respondent = new SurveyRespondentDO().setSurveyId(survey.getId())
                .setType(SurveyRespondentTypeEnum.EXTERNAL.getType())
                .setSource(SurveyRespondentSourceEnum.ASSIGNED.getSource())
                .setExtKey(extKey).setExtName(name)
                .setSubmitCount(submitCount);
        respondentMapper.insert(respondent);
        return respondent;
    }

    @SafeVarargs
    private static MockMultipartFile buildFile(List<String>... rows) {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        FesodSheet.write(outputStream).sheet("填报对象").doWrite(Arrays.asList(rows));
        return new MockMultipartFile("file", "respondent.xlsx", null, outputStream.toByteArray());
    }

    /**
     * 模拟 5 名应填员工中有 3 名未填：10、11 有邮箱，12 没有邮箱
     */
    private void mockUnfilledUser() {
        doReturn(new SurveyUnfilledUserRespBO(5, Arrays.asList(buildUser(10L, "a@iocoder.cn"),
                buildUser(11L, "b@iocoder.cn"), buildUser(12L, "")))).when(respondentService).getUnfilledUser(any());
    }

    private SurveyMailInviteSendReqVO buildInviteReqVO(String range, String... mails) {
        return new SurveyMailInviteSendReqVO().setSurveyId(survey.getId()).setRange(range).setMails(Arrays.asList(mails));
    }

    private SurveyRespondentRemindReqVO buildRemindReqVO(String... channels) {
        return new SurveyRespondentRemindReqVO().setSurveyId(survey.getId())
                .setChannels(new HashSet<>(Arrays.asList(channels)));
    }

    private static AdminUserRespDTO buildUser(Long id, String email) {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(id);
        user.setNickname("用户" + id);
        user.setEmail(email);
        return user;
    }

    private List<MailSendSingleToUserReqDTO> getMailList(int count) {
        ArgumentCaptor<MailSendSingleToUserReqDTO> captor = ArgumentCaptor.forClass(MailSendSingleToUserReqDTO.class);
        verify(mailSendApi, times(count)).sendSingleMailToAdmin(captor.capture());
        return captor.getAllValues();
    }

}

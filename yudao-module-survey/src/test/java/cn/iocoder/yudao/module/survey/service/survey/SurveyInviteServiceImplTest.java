package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseRedisUnitTest;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyMailInviteSendReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyMailSubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetRemindReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetUnfilledCountRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyTargetDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.service.open.SurveyFormService;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyUnfilledUserRespBO;
import cn.iocoder.yudao.module.system.api.mail.MailSendApi;
import cn.iocoder.yudao.module.system.api.mail.dto.MailSendSingleToUserReqDTO;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyMailInviteSendReqVO.*;
import static cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetRemindReqVO.CHANNEL_MAIL;
import static cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetRemindReqVO.CHANNEL_NOTIFY;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.buildSurvey;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OWNER_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyInviteServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyInviteServiceImpl.class, SurveyUrlBuilder.class, SpringUtil.class})
public class SurveyInviteServiceImplTest extends BaseRedisUnitTest {

    @Resource
    private SurveyInviteServiceImpl inviteService;

    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private SurveyFormService formService;
    @MockitoBean
    private SurveyTargetService targetService;
    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private MailSendApi mailSendApi;
    @MockitoBean
    private NotifyMessageSendApi notifyMessageSendApi;
    @MockitoBean
    private WebProperties webProperties;

    private SurveyDO survey;

    @BeforeEach
    public void setUp() {
        survey = buildSurvey(new SurveyDO.Collect()).setId(RandomUtil.randomLong(1, Integer.MAX_VALUE))
                .setCode("Ab12Cd34");
        when(permissionService.validatePermission(any(), any(), any())).thenReturn(survey);
        when(versionService.getPublishedTitle(any())).thenReturn("发布版标题");
        WebProperties.Ui ui = new WebProperties.Ui();
        ui.setUrl("https://www.iocoder.cn/");
        when(webProperties.getAdminUi()).thenReturn(ui);
        // 10、11 有邮箱，12 没有邮箱
        when(targetService.getUnfilledUser(any())).thenReturn(new SurveyUnfilledUserRespBO(5, Arrays.asList(
                buildUser(10L, "a@iocoder.cn"), buildUser(11L, "b@iocoder.cn"), buildUser(12L, ""))));
    }

    @Test
    public void testSendMailInvite_manual() {
        // mock 方法：第一封发送失败
        when(mailSendApi.sendSingleMailToAdmin(any())).thenThrow(new IllegalStateException("发送失败")).thenReturn(1L);

        // 调用
        SurveyMailSubmitRespVO respVO = inviteService.sendMailInvite(OWNER_ID, buildInviteReqVO(RANGE_MANUAL,
                "a@iocoder.cn", " A@iocoder.cn ", "", "b@iocoder.cn"));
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
        // mock 数据
        survey.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode());

        // 调用
        SurveyMailSubmitRespVO respVO = inviteService.sendMailInvite(OWNER_ID, buildInviteReqVO(RANGE_INTERNAL_UNFILLED));
        // 断言：没有邮箱的跳过
        assertEquals(new SurveyMailSubmitRespVO(2, 1), respVO);
        assertEquals("用户10", getMailList(2).get(0).getTemplateParams().get("name"));

        // 调用，并断言异常：手工邮箱无法对应到员工
        assertServiceException(() -> inviteService.sendMailInvite(OWNER_ID,
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn")), MAIL_INVITE_INTERNAL_MANUAL);
    }

    @Test
    public void testSendMailInvite_whitelist() {
        // mock 方法
        survey.setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode());
        when(versionService.getPublishedTitle(any())).thenReturn(StrUtil.repeat('问', 200));
        when(targetService.getUnfilledExternalTargetList(eq(survey.getId()))).thenReturn(Arrays.asList(
                new SurveyTargetDO().setExtKey("CODE1").setExtEmail("a@iocoder.cn").setExtName(StrUtil.repeat('张', 50)),
                new SurveyTargetDO().setExtKey("CODE2")));

        // 调用
        SurveyMailSubmitRespVO respVO = inviteService.sendMailInvite(OWNER_ID, buildInviteReqVO(RANGE_WHITELIST_UNFILLED));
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
        when(targetService.getUnfilledExternalTargetList(eq(survey.getId()))).thenReturn(Collections.singletonList(
                new SurveyTargetDO().setExtKey("CODE1").setExtEmail("A@iocoder.cn").setExtName("张三")));

        // 调用，并断言异常：包含名单外的邮箱时整体拒绝
        assertServiceException(() -> inviteService.sendMailInvite(OWNER_ID,
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn", "c@iocoder.cn")), MAIL_INVITE_NOT_IN_LIST, "c@iocoder.cn");
        // 断言：没有发出邮件
        verifyNoInteractions(mailSendApi);

        // 调用：名单内的邮箱，不区分大小写
        inviteService.sendMailInvite(OWNER_ID, buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn"));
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
        assertServiceException(() -> inviteService.sendMailInvite(OWNER_ID,
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn")), TARGET_ANONYMOUS_NOT_ALLOWED, "手工填写邮箱");
        // 断言：没有发出邮件
        verifyNoInteractions(mailSendApi);
    }

    @Test
    public void testSendMailInvite_invalid() {
        // 调用，并断言异常
        assertServiceException(() -> inviteService.sendMailInvite(OWNER_ID, buildInviteReqVO(RANGE_MANUAL, "abc")),
                MAIL_INVITE_ADDRESS_INVALID, "abc");
        assertServiceException(() -> inviteService.sendMailInvite(OWNER_ID, buildInviteReqVO(RANGE_INTERNAL_UNFILLED)),
                MAIL_INVITE_EMPTY);

        // 调用，并断言异常：名额已满
        doThrow(exception(PUBLIC_NOT_OPEN, "问卷名额已满")).when(formService).validateOpen(survey);
        assertServiceException(() -> inviteService.sendMailInvite(OWNER_ID,
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn")), PUBLIC_NOT_OPEN, "问卷名额已满");

        // 调用，并断言异常：已暂停、未发布
        survey.setStatus(SurveyStatusEnum.PAUSED.getStatus());
        assertServiceException(() -> inviteService.sendMailInvite(OWNER_ID,
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn")), SURVEY_STATUS_ERROR);
        survey.setVersion(null);
        assertServiceException(() -> inviteService.sendMailInvite(OWNER_ID,
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn")), SURVEY_NOT_PUBLISHED);
        // 断言：没有发出邮件
        verifyNoInteractions(mailSendApi);
    }

    @Test
    public void testSendMailInvite_noPermission() {
        // mock 方法：仅编辑的协作者
        when(permissionService.validatePermission(any(), any(), eq(SurveyPermissionLevelEnum.ADMIN)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言：公开问卷的手工邮箱与填写情况无关，只需要编辑权限
        assertEquals(new SurveyMailSubmitRespVO(1, 0), inviteService.sendMailInvite(OWNER_ID,
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn")));

        // 调用，并断言异常：未填写的员工、未填写的外部名单
        survey.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode());
        assertServiceException(() -> inviteService.sendMailInvite(OWNER_ID, buildInviteReqVO(RANGE_INTERNAL_UNFILLED)),
                SURVEY_NO_PERMISSION);
        survey.setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode()).setAnonymous(false);
        assertServiceException(() -> inviteService.sendMailInvite(OWNER_ID, buildInviteReqVO(RANGE_WHITELIST_UNFILLED)),
                SURVEY_NO_PERMISSION);

        // 调用，并断言异常：不能借白名单的手工邮箱试探谁填写过
        assertServiceException(() -> inviteService.sendMailInvite(OWNER_ID,
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn")), SURVEY_NO_PERMISSION);
        // 断言：没有查询名单
        verifyNoInteractions(targetService);
    }

    @Test
    public void testGetUnfilledCount() {
        // mock 数据
        survey.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setAnonymous(false);

        // 调用
        SurveyTargetUnfilledCountRespVO respVO = inviteService.getUnfilledCount(OWNER_ID, survey.getId());
        // 断言
        assertEquals(new SurveyTargetUnfilledCountRespVO().setTargetCount(5).setFilledCount(2).setUnfilledCount(3)
                .setNoMailCount(1).setAnonymous(false), respVO);

        // 调用，并断言：公开问卷没有内部对象
        survey.setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode());
        assertEquals(0, inviteService.getUnfilledCount(OWNER_ID, survey.getId()).getTargetCount());
    }

    @Test
    public void testRemindUnfilled_success() {
        // mock 数据
        survey.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode())
                .setEndTime(LocalDateTime.of(2099, 12, 31, 18, 0));
        // mock 方法：站内信第 1 条失败，不影响其它人与邮件
        when(notifyMessageSendApi.sendSingleMessageToAdmin(any())).thenThrow(new IllegalStateException("模板不存在"))
                .thenReturn(1L);

        // 调用
        SurveyMailSubmitRespVO respVO = inviteService.remindUnfilled(OWNER_ID, buildRemindReqVO(CHANNEL_NOTIFY, CHANNEL_MAIL));
        // 断言：站内信发给所有人，邮件只发给有邮箱的
        assertEquals(new SurveyMailSubmitRespVO(3, 0), respVO);
        verify(notifyMessageSendApi, times(3)).sendSingleMessageToAdmin(any());
        Map<String, Object> templateParams = getMailList(2).get(0).getTemplateParams();
        assertEquals("发布版标题", templateParams.get("title"));
        assertEquals("2099-12-31 18:00", templateParams.get("endTime"));
    }

    @Test
    public void testRemindUnfilled_onlyMail() {
        // mock 数据
        survey.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode());

        // 调用，并断言：没有邮箱的跳过
        assertEquals(new SurveyMailSubmitRespVO(2, 1),
                inviteService.remindUnfilled(OWNER_ID, buildRemindReqVO(CHANNEL_MAIL)));
        // 断言：只发送邮件
        verify(mailSendApi, times(2)).sendSingleMailToAdmin(any());
        verifyNoInteractions(notifyMessageSendApi);
    }

    @Test
    public void testRemindUnfilled_invalid() {
        // 调用，并断言异常：公开问卷没有内部对象
        assertServiceException(() -> inviteService.remindUnfilled(OWNER_ID, buildRemindReqVO(CHANNEL_NOTIFY)),
                TARGET_REMIND_EMPTY);

        // 调用，并断言异常：未在收集中
        survey.setStatus(SurveyStatusEnum.PAUSED.getStatus());
        assertServiceException(() -> inviteService.remindUnfilled(OWNER_ID, buildRemindReqVO(CHANNEL_NOTIFY)),
                SURVEY_STATUS_ERROR);
        // 断言：没有发送
        verifyNoInteractions(mailSendApi, notifyMessageSendApi);
    }

    @Test
    public void testRemindUnfilled_noPermission() {
        // mock 方法：仅编辑的协作者
        when(permissionService.validatePermission(any(), any(), eq(SurveyPermissionLevelEnum.ADMIN)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> inviteService.getUnfilledCount(OWNER_ID, survey.getId()), SURVEY_NO_PERMISSION);
        assertServiceException(() -> inviteService.remindUnfilled(OWNER_ID, buildRemindReqVO(CHANNEL_NOTIFY)),
                SURVEY_NO_PERMISSION);
        // 断言：没有查询未填员工，也没有发送
        verifyNoInteractions(targetService, mailSendApi, notifyMessageSendApi);
    }

    private SurveyMailInviteSendReqVO buildInviteReqVO(String range, String... mails) {
        return new SurveyMailInviteSendReqVO().setSurveyId(survey.getId()).setRange(range).setMails(Arrays.asList(mails));
    }

    private SurveyTargetRemindReqVO buildRemindReqVO(String... channels) {
        return new SurveyTargetRemindReqVO().setSurveyId(survey.getId())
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

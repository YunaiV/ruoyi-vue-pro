package cn.iocoder.yudao.module.mp.service.message;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mp.controller.admin.message.vo.template.MpMessageTemplateListReqVO;
import cn.iocoder.yudao.module.mp.controller.admin.message.vo.template.MpMessageTemplateSendReqVO;
import cn.iocoder.yudao.module.mp.dal.dataobject.account.MpAccountDO;
import cn.iocoder.yudao.module.mp.dal.dataobject.message.MpMessageTemplateDO;
import cn.iocoder.yudao.module.mp.dal.dataobject.user.MpUserDO;
import cn.iocoder.yudao.module.mp.dal.mysql.message.MpMessageTemplateMapper;
import cn.iocoder.yudao.module.mp.framework.mp.core.MpServiceFactory;
import cn.iocoder.yudao.module.mp.service.account.MpAccountService;
import cn.iocoder.yudao.module.mp.service.user.MpUserService;
import jakarta.annotation.Resource;
import me.chanjar.weixin.common.error.WxError;
import me.chanjar.weixin.common.error.WxErrorException;
import me.chanjar.weixin.mp.api.WxMpService;
import me.chanjar.weixin.mp.api.WxMpTemplateMsgService;
import me.chanjar.weixin.mp.bean.template.WxMpTemplate;
import me.chanjar.weixin.mp.bean.template.WxMpTemplateData;
import me.chanjar.weixin.mp.bean.template.WxMpTemplateMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.MESSAGE_TEMPLATE_DELETE_FAIL;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.MESSAGE_TEMPLATE_SEND_FAIL;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MpMessageTemplateServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(MpMessageTemplateServiceImpl.class)
public class MpMessageTemplateServiceImplTest extends BaseDbUnitTest {

    private static final Long ACCOUNT_ID = 1L;
    private static final String APP_ID = "wx_app";
    private static final Long OTHER_ACCOUNT_ID = 2L;
    private static final String OTHER_APP_ID = "wx_other";

    @Resource
    private MpMessageTemplateServiceImpl messageTemplateService;

    @Resource
    private MpMessageTemplateMapper mpMessageTemplateMapper;

    @MockitoBean
    private MpAccountService mpAccountService;
    @MockitoBean
    private MpUserService mpUserService;
    @MockitoBean
    private MpServiceFactory mpServiceFactory;

    @Test
    public void testSyncMessageTemplate_success() throws WxErrorException {
        // mock 数据（当前公众号：模板 tpl_keep 仍在平台上，模板 tpl_removed 已在平台上被删除）
        MpMessageTemplateDO keepTemplate = insertTemplate(ACCOUNT_ID, APP_ID, "tpl_keep", "旧标题");
        MpMessageTemplateDO removedTemplate = insertTemplate(ACCOUNT_ID, APP_ID, "tpl_removed", "平台已删除");
        // mock 数据（其它公众号的模板：tpl_new 与平台新增的编号相同，tpl_other 不在平台返回的列表里）
        MpMessageTemplateDO otherSameTemplate = insertTemplate(OTHER_ACCOUNT_ID, OTHER_APP_ID, "tpl_new", "其它公众号的同号模板");
        MpMessageTemplateDO otherTemplate = insertTemplate(OTHER_ACCOUNT_ID, OTHER_APP_ID, "tpl_other", "其它公众号的模板");
        // mock 方法（公众号账号）
        when(mpAccountService.getRequiredAccount(eq(ACCOUNT_ID)))
                .thenReturn(new MpAccountDO().setId(ACCOUNT_ID).setAppId(APP_ID));
        // mock 方法（公众号平台的最新模板）
        WxMpTemplateMsgService wxTemplateMsgService = mock(WxMpTemplateMsgService.class);
        WxMpService mpService = mock(WxMpService.class);
        when(mpServiceFactory.getRequiredMpService(eq(ACCOUNT_ID))).thenReturn(mpService);
        when(mpService.getTemplateMsgService()).thenReturn(wxTemplateMsgService);
        when(wxTemplateMsgService.getAllPrivateTemplate()).thenReturn(Arrays.asList(
                buildWxTemplate("tpl_keep", "新标题"), buildWxTemplate("tpl_new", "平台新增")));

        // 调用
        messageTemplateService.syncMessageTemplate(ACCOUNT_ID);
        // 断言：已有的更新、平台新增的插入、平台已删除的删除
        MpMessageTemplateListReqVO listReqVO = new MpMessageTemplateListReqVO().setAccountId(ACCOUNT_ID);
        Map<String, MpMessageTemplateDO> templates = convertMap(
                messageTemplateService.getMessageTemplateList(listReqVO), MpMessageTemplateDO::getTemplateId);
        assertEquals(2, templates.size());
        assertEquals(keepTemplate.getId(), templates.get("tpl_keep").getId());
        assertEquals("新标题", templates.get("tpl_keep").getTitle());
        assertEquals("平台新增", templates.get("tpl_new").getTitle());
        assertEquals(APP_ID, templates.get("tpl_new").getAppId());
        assertEquals("{{first.DATA}}", templates.get("tpl_new").getContent());
        assertNull(mpMessageTemplateMapper.selectById(removedTemplate.getId()));
        // 断言：其它公众号的模板既不被更新，也不被删除
        assertEquals("其它公众号的同号模板", mpMessageTemplateMapper.selectById(otherSameTemplate.getId()).getTitle());
        assertEquals("其它公众号的模板", mpMessageTemplateMapper.selectById(otherTemplate.getId()).getTitle());
    }

    @Test
    public void testDeleteMessageTemplate_wxError() throws WxErrorException {
        // mock 数据
        MpMessageTemplateDO dbTemplate = insertTemplate(ACCOUNT_ID, APP_ID, "tpl_01", "标题");
        // mock 方法（公众号平台报错）
        WxMpTemplateMsgService wxTemplateMsgService = mockTemplateMsgService();
        when(wxTemplateMsgService.delPrivateTemplate(eq("tpl_01")))
                .thenThrow(new WxErrorException(WxError.builder().errorCode(40037).errorMsg("invalid template_id").build()));

        // 调用，并断言异常
        assertServiceException(() -> messageTemplateService.deleteMessageTemplate(dbTemplate.getId()),
                MESSAGE_TEMPLATE_DELETE_FAIL, "invalid template_id");
        // 断言：模板未被删除
        assertNotNull(mpMessageTemplateMapper.selectById(dbTemplate.getId()));
    }

    @Test
    public void testSendMessageTemplate_success() throws WxErrorException {
        // mock 数据
        MpMessageTemplateDO dbTemplate = insertTemplate(ACCOUNT_ID, APP_ID, "tpl_01", "标题");
        // 准备参数
        MpMessageTemplateSendReqVO reqVO = new MpMessageTemplateSendReqVO().setId(dbTemplate.getId()).setUserId(10L)
                .setUrl("https://www.iocoder.cn/").setData(Collections.singletonMap("first", "你好"));
        // mock 方法（粉丝）
        when(mpUserService.getRequiredUser(eq(10L)))
                .thenReturn(new MpUserDO().setId(10L).setAppId(APP_ID).setOpenid("openid_01"));
        // mock 方法（公众号平台）
        WxMpTemplateMsgService wxTemplateMsgService = mockTemplateMsgService();

        // 调用
        messageTemplateService.sendMessageTemplate(reqVO);
        // 断言：发送的是公众号平台的模板编号、粉丝的 openid 和模板数据
        ArgumentCaptor<WxMpTemplateMessage> captor = ArgumentCaptor.forClass(WxMpTemplateMessage.class);
        verify(wxTemplateMsgService).sendTemplateMsg(captor.capture());
        WxMpTemplateMessage templateMessage = captor.getValue();
        assertEquals("tpl_01", templateMessage.getTemplateId());
        assertEquals("openid_01", templateMessage.getToUser());
        assertEquals("https://www.iocoder.cn/", templateMessage.getUrl());
        assertNull(templateMessage.getMiniProgram());
        assertEquals(Collections.singletonList(new WxMpTemplateData("first", "你好")), templateMessage.getData());
    }

    @Test
    public void testSendMessageTemplate_wxError() throws WxErrorException {
        // mock 数据
        MpMessageTemplateDO dbTemplate = insertTemplate(ACCOUNT_ID, APP_ID, "tpl_01", "标题");
        // 准备参数
        MpMessageTemplateSendReqVO reqVO = new MpMessageTemplateSendReqVO().setId(dbTemplate.getId()).setUserId(10L);
        // mock 方法（粉丝）
        when(mpUserService.getRequiredUser(eq(10L)))
                .thenReturn(new MpUserDO().setId(10L).setAppId(APP_ID).setOpenid("openid_01"));
        // mock 方法（公众号平台报错：粉丝未关注）
        WxMpTemplateMsgService wxTemplateMsgService = mockTemplateMsgService();
        when(wxTemplateMsgService.sendTemplateMsg(any(WxMpTemplateMessage.class)))
                .thenThrow(new WxErrorException(WxError.builder().errorCode(43004).errorMsg("require subscribe").build()));

        // 调用，并断言异常
        assertServiceException(() -> messageTemplateService.sendMessageTemplate(reqVO),
                MESSAGE_TEMPLATE_SEND_FAIL, "require subscribe");
    }

    private MpMessageTemplateDO insertTemplate(Long accountId, String appId, String templateId, String title) {
        MpMessageTemplateDO template = new MpMessageTemplateDO().setAccountId(accountId).setAppId(appId)
                .setTemplateId(templateId).setTitle(title).setContent("旧内容");
        mpMessageTemplateMapper.insert(template);
        return template;
    }

    private static WxMpTemplate buildWxTemplate(String templateId, String title) {
        WxMpTemplate wxTemplate = new WxMpTemplate();
        wxTemplate.setTemplateId(templateId);
        wxTemplate.setTitle(title);
        wxTemplate.setContent("{{first.DATA}}");
        return wxTemplate;
    }

    private WxMpTemplateMsgService mockTemplateMsgService() {
        WxMpService mpService = mock(WxMpService.class);
        WxMpTemplateMsgService wxTemplateMsgService = mock(WxMpTemplateMsgService.class);
        when(mpServiceFactory.getRequiredMpService(eq(APP_ID))).thenReturn(mpService);
        when(mpService.getTemplateMsgService()).thenReturn(wxTemplateMsgService);
        return wxTemplateMsgService;
    }

}

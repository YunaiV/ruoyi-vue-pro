package cn.iocoder.yudao.module.mp.service.message;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mp.controller.admin.message.vo.message.MpMessageSendReqVO;
import cn.iocoder.yudao.module.mp.dal.dataobject.account.MpAccountDO;
import cn.iocoder.yudao.module.mp.dal.dataobject.message.MpMessageDO;
import cn.iocoder.yudao.module.mp.dal.dataobject.user.MpUserDO;
import cn.iocoder.yudao.module.mp.dal.mysql.message.MpMessageMapper;
import cn.iocoder.yudao.module.mp.enums.message.MpMessageSendFromEnum;
import cn.iocoder.yudao.module.mp.framework.mp.core.MpServiceFactory;
import cn.iocoder.yudao.module.mp.service.account.MpAccountService;
import cn.iocoder.yudao.module.mp.service.material.MpMaterialService;
import cn.iocoder.yudao.module.mp.service.message.bo.MpMessageSendOutReqBO;
import cn.iocoder.yudao.module.mp.service.user.MpUserService;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import me.chanjar.weixin.common.api.WxConsts;
import me.chanjar.weixin.common.error.WxError;
import me.chanjar.weixin.common.error.WxErrorException;
import me.chanjar.weixin.mp.api.WxMpKefuService;
import me.chanjar.weixin.mp.api.WxMpService;
import me.chanjar.weixin.mp.bean.kefu.WxMpKefuMessage;
import me.chanjar.weixin.mp.bean.message.WxMpXmlMessage;
import me.chanjar.weixin.mp.bean.message.WxMpXmlOutImageMessage;
import me.chanjar.weixin.mp.bean.message.WxMpXmlOutMessage;
import me.chanjar.weixin.mp.bean.message.WxMpXmlOutTextMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.MESSAGE_SEND_FAIL;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MpMessageServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({MpMessageServiceImpl.class, ValidationAutoConfiguration.class})
public class MpMessageServiceImplTest extends BaseDbUnitTest {

    private static final Long ACCOUNT_ID = 1L;
    private static final String APP_ID = "wx_app";
    private static final Long USER_ID = 10L;
    private static final String OPENID = "openid_01";

    @Resource
    private MpMessageServiceImpl messageService;

    @Resource
    private MpMessageMapper mpMessageMapper;

    @MockitoBean
    private MpAccountService mpAccountService;
    @MockitoBean
    private MpUserService mpUserService;
    @MockitoBean
    private MpMaterialService mpMaterialService;
    @MockitoBean
    private MpServiceFactory mpServiceFactory;

    @BeforeEach
    public void setUp() {
        // mock 方法（公众号账号和粉丝）
        MpAccountDO account = new MpAccountDO().setId(ACCOUNT_ID).setAppId(APP_ID).setAccount("gh_yudao");
        MpUserDO user = new MpUserDO().setId(USER_ID).setAccountId(ACCOUNT_ID).setAppId(APP_ID).setOpenid(OPENID);
        when(mpAccountService.getAccountFromCache(eq(APP_ID))).thenReturn(account);
        when(mpAccountService.getRequiredAccount(eq(ACCOUNT_ID))).thenReturn(account);
        when(mpUserService.getUserByAppIdAndOpenid(eq(APP_ID), eq(OPENID))).thenReturn(user);
        when(mpUserService.getRequiredUser(eq(USER_ID))).thenReturn(user);
    }

    @Test
    public void testReceiveMessage_text() {
        // 准备参数
        WxMpXmlMessage wxMessage = new WxMpXmlMessage();
        wxMessage.setFromUser(OPENID);
        wxMessage.setMsgType(WxConsts.XmlMsgType.TEXT);
        wxMessage.setContent("你好");
        wxMessage.setMsgId(1001L);

        // 调用
        messageService.receiveMessage(mock(WxMpService.class), APP_ID, wxMessage);
        // 断言：记录粉丝发给公众号的消息
        MpMessageDO message = getOnlyMessage();
        assertEquals(1001L, message.getMsgId());
        assertEquals(ACCOUNT_ID, message.getAccountId());
        assertEquals(APP_ID, message.getAppId());
        assertEquals(USER_ID, message.getUserId());
        assertEquals(OPENID, message.getOpenid());
        assertEquals(WxConsts.XmlMsgType.TEXT, message.getType());
        assertEquals(MpMessageSendFromEnum.USER_TO_MP.getFrom(), message.getSendFrom());
        assertEquals("你好", message.getContent());
    }

    @Test
    public void testReceiveMessage_image() {
        // 准备参数
        WxMpXmlMessage wxMessage = new WxMpXmlMessage();
        wxMessage.setFromUser(OPENID);
        wxMessage.setMsgType(WxConsts.XmlMsgType.IMAGE);
        wxMessage.setMediaId("media_01");
        // mock 方法（媒体文件转存到文件服务）
        when(mpMaterialService.downloadMaterialUrl(eq(ACCOUNT_ID), eq("media_01"), eq(WxConsts.MediaFileType.IMAGE)))
                .thenReturn("https://www.iocoder.cn/media_01.jpg");

        // 调用
        messageService.receiveMessage(mock(WxMpService.class), APP_ID, wxMessage);
        // 断言：媒体文件的地址是文件服务的地址
        MpMessageDO message = getOnlyMessage();
        assertEquals("media_01", message.getMediaId());
        assertEquals("https://www.iocoder.cn/media_01.jpg", message.getMediaUrl());
    }

    @Test
    public void testSendOutMessage_text() {
        // 准备参数
        MpMessageSendOutReqBO sendReqBO = new MpMessageSendOutReqBO().setAppId(APP_ID).setOpenid(OPENID)
                .setType(WxConsts.XmlMsgType.TEXT).setContent("欢迎关注");

        // 调用
        WxMpXmlOutMessage outMessage = messageService.sendOutMessage(sendReqBO);
        // 断言：返回被动回复的消息，发送方是公众号的微信号，接收方是粉丝
        WxMpXmlOutTextMessage textMessage = assertInstanceOf(WxMpXmlOutTextMessage.class, outMessage);
        assertEquals("gh_yudao", textMessage.getFromUserName());
        assertEquals(OPENID, textMessage.getToUserName());
        assertEquals("欢迎关注", textMessage.getContent());
        // 断言：记录公众号发给粉丝的消息
        MpMessageDO message = getOnlyMessage();
        assertEquals(ACCOUNT_ID, message.getAccountId());
        assertEquals(APP_ID, message.getAppId());
        assertEquals(USER_ID, message.getUserId());
        assertEquals(OPENID, message.getOpenid());
        assertEquals(WxConsts.XmlMsgType.TEXT, message.getType());
        assertEquals(MpMessageSendFromEnum.MP_TO_USER.getFrom(), message.getSendFrom());
        assertEquals("欢迎关注", message.getContent());
    }

    @Test
    public void testSendOutMessage_image() {
        // 准备参数
        MpMessageSendOutReqBO sendReqBO = new MpMessageSendOutReqBO().setAppId(APP_ID).setOpenid(OPENID)
                .setType(WxConsts.XmlMsgType.IMAGE).setMediaId("media_01");
        // mock 方法（素材的文件服务地址）
        when(mpMaterialService.downloadMaterialUrl(eq(ACCOUNT_ID), eq("media_01"), eq(WxConsts.MediaFileType.IMAGE)))
                .thenReturn("https://www.iocoder.cn/media_01.jpg");

        // 调用
        WxMpXmlOutMessage outMessage = messageService.sendOutMessage(sendReqBO);
        // 断言
        WxMpXmlOutImageMessage imageMessage = assertInstanceOf(WxMpXmlOutImageMessage.class, outMessage);
        assertEquals("media_01", imageMessage.getMediaId());
        MpMessageDO message = getOnlyMessage();
        assertEquals("media_01", message.getMediaId());
        assertEquals("https://www.iocoder.cn/media_01.jpg", message.getMediaUrl());
    }

    @Test
    public void testSendOutMessage_textWithoutContent() {
        // 准备参数：文本消息没有内容
        MpMessageSendOutReqBO sendReqBO = new MpMessageSendOutReqBO().setAppId(APP_ID).setOpenid(OPENID)
                .setType(WxConsts.XmlMsgType.TEXT);

        // 调用，并断言异常
        assertThrows(ConstraintViolationException.class, () -> messageService.sendOutMessage(sendReqBO));
        // 断言：没有记录消息
        assertEquals(0, mpMessageMapper.selectCount());
    }

    @Test
    public void testSendKefuMessage_success() throws WxErrorException {
        // 准备参数
        MpMessageSendReqVO reqVO = new MpMessageSendReqVO().setUserId(USER_ID)
                .setType(WxConsts.KefuMsgType.TEXT).setContent("你好呀");
        // mock 方法（公众号平台的客服接口）
        WxMpKefuService wxKefuService = mockKefuService();

        // 调用
        MpMessageDO result = messageService.sendKefuMessage(reqVO);
        // 断言：发给粉丝的 openid
        ArgumentCaptor<WxMpKefuMessage> captor = ArgumentCaptor.forClass(WxMpKefuMessage.class);
        verify(wxKefuService).sendKefuMessageWithResponse(captor.capture());
        assertEquals(OPENID, captor.getValue().getToUser());
        assertEquals(WxConsts.KefuMsgType.TEXT, captor.getValue().getMsgType());
        assertEquals("你好呀", captor.getValue().getContent());
        // 断言：记录公众号发给粉丝的消息
        MpMessageDO message = getOnlyMessage();
        assertEquals(result.getId(), message.getId());
        assertEquals(ACCOUNT_ID, message.getAccountId());
        assertEquals(USER_ID, message.getUserId());
        assertEquals(OPENID, message.getOpenid());
        assertEquals(WxConsts.XmlMsgType.TEXT, message.getType());
        assertEquals(MpMessageSendFromEnum.MP_TO_USER.getFrom(), message.getSendFrom());
        assertEquals("你好呀", message.getContent());
    }

    @Test
    public void testSendKefuMessage_wxError() throws WxErrorException {
        // 准备参数
        MpMessageSendReqVO reqVO = new MpMessageSendReqVO().setUserId(USER_ID)
                .setType(WxConsts.KefuMsgType.TEXT).setContent("你好呀");
        // mock 方法（公众号平台报错：超过 48 小时不能发客服消息）
        WxMpKefuService wxKefuService = mockKefuService();
        when(wxKefuService.sendKefuMessageWithResponse(any(WxMpKefuMessage.class)))
                .thenThrow(new WxErrorException(WxError.builder().errorCode(45015).errorMsg("response out of time limit").build()));

        // 调用，并断言异常
        assertServiceException(() -> messageService.sendKefuMessage(reqVO), MESSAGE_SEND_FAIL, "response out of time limit");
        // 断言：发送失败不记录消息
        assertEquals(0, mpMessageMapper.selectCount());
    }

    private WxMpKefuService mockKefuService() {
        WxMpService mpService = mock(WxMpService.class);
        WxMpKefuService wxKefuService = mock(WxMpKefuService.class);
        when(mpServiceFactory.getRequiredMpService(eq(APP_ID))).thenReturn(mpService);
        when(mpService.getKefuService()).thenReturn(wxKefuService);
        return wxKefuService;
    }

    private MpMessageDO getOnlyMessage() {
        List<MpMessageDO> messages = mpMessageMapper.selectList();
        assertEquals(1, messages.size());
        return messages.get(0);
    }

}

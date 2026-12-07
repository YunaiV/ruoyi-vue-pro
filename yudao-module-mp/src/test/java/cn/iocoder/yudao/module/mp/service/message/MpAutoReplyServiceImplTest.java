package cn.iocoder.yudao.module.mp.service.message;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mp.controller.admin.message.vo.autoreply.MpAutoReplyCreateReqVO;
import cn.iocoder.yudao.module.mp.controller.admin.message.vo.autoreply.MpAutoReplyUpdateReqVO;
import cn.iocoder.yudao.module.mp.dal.dataobject.account.MpAccountDO;
import cn.iocoder.yudao.module.mp.dal.dataobject.message.MpAutoReplyDO;
import cn.iocoder.yudao.module.mp.dal.mysql.message.MpAutoReplyMapper;
import cn.iocoder.yudao.module.mp.enums.message.MpAutoReplyMatchEnum;
import cn.iocoder.yudao.module.mp.enums.message.MpAutoReplyTypeEnum;
import cn.iocoder.yudao.module.mp.service.account.MpAccountService;
import cn.iocoder.yudao.module.mp.service.message.bo.MpMessageSendOutReqBO;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import me.chanjar.weixin.common.api.WxConsts;
import me.chanjar.weixin.mp.bean.message.WxMpXmlMessage;
import me.chanjar.weixin.mp.bean.message.WxMpXmlOutMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.AUTO_REPLY_ADD_KEYWORD_FAIL_EXISTS;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.AUTO_REPLY_ADD_MESSAGE_FAIL_EXISTS;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.AUTO_REPLY_ADD_SUBSCRIBE_FAIL_EXISTS;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.AUTO_REPLY_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MpAutoReplyServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({MpAutoReplyServiceImpl.class, ValidationAutoConfiguration.class})
public class MpAutoReplyServiceImplTest extends BaseDbUnitTest {

    private static final Long ACCOUNT_ID = 1L;
    private static final String APP_ID = "wx_app";
    private static final Long OTHER_ACCOUNT_ID = 2L;
    private static final String OTHER_APP_ID = "wx_other";

    @Resource
    private MpAutoReplyServiceImpl autoReplyService;

    @Resource
    private MpAutoReplyMapper mpAutoReplyMapper;

    @MockitoBean
    private MpMessageService mpMessageService;
    @MockitoBean
    private MpAccountService mpAccountService;

    @Test
    public void testCreateAutoReply_success() {
        // mock 数据（其它公众号已有相同关键字）
        insertKeywordReply(OTHER_ACCOUNT_ID, OTHER_APP_ID, "你好", MpAutoReplyMatchEnum.ALL, "其它公众号的回复");
        // 准备参数
        MpAutoReplyCreateReqVO reqVO = new MpAutoReplyCreateReqVO();
        reqVO.setAccountId(ACCOUNT_ID);
        reqVO.setType(MpAutoReplyTypeEnum.KEYWORD.getType()).setRequestKeyword("你好")
                .setRequestMatch(MpAutoReplyMatchEnum.ALL.getMatch())
                .setResponseMessageType(WxConsts.XmlMsgType.TEXT).setResponseContent("你也好");
        // mock 方法（公众号账号）
        when(mpAccountService.getRequiredAccount(eq(ACCOUNT_ID)))
                .thenReturn(new MpAccountDO().setId(ACCOUNT_ID).setAppId(APP_ID));

        // 调用
        Long id = autoReplyService.createAutoReply(reqVO);
        // 断言：冲突只在同一个公众号内判断，appId 取自账号
        MpAutoReplyDO autoReply = mpAutoReplyMapper.selectById(id);
        assertEquals(ACCOUNT_ID, autoReply.getAccountId());
        assertEquals(APP_ID, autoReply.getAppId());
        assertEquals(MpAutoReplyTypeEnum.KEYWORD.getType(), autoReply.getType());
        assertEquals("你好", autoReply.getRequestKeyword());
        assertEquals(MpAutoReplyMatchEnum.ALL.getMatch(), autoReply.getRequestMatch());
        assertEquals(WxConsts.XmlMsgType.TEXT, autoReply.getResponseMessageType());
        assertEquals("你也好", autoReply.getResponseContent());
    }

    @Test
    public void testCreateAutoReply_keywordExists() {
        // mock 数据（同一公众号已有相同关键字）
        insertKeywordReply(ACCOUNT_ID, APP_ID, "你好", MpAutoReplyMatchEnum.ALL, "已有的回复");
        // 准备参数
        MpAutoReplyCreateReqVO reqVO = new MpAutoReplyCreateReqVO();
        reqVO.setAccountId(ACCOUNT_ID);
        reqVO.setType(MpAutoReplyTypeEnum.KEYWORD.getType()).setRequestKeyword("你好")
                .setRequestMatch(MpAutoReplyMatchEnum.LIKE.getMatch())
                .setResponseMessageType(WxConsts.XmlMsgType.TEXT).setResponseContent("新的回复");

        // 调用，并断言异常
        assertServiceException(() -> autoReplyService.createAutoReply(reqVO), AUTO_REPLY_ADD_KEYWORD_FAIL_EXISTS);
        // 断言：没有新增
        assertEquals(1, mpAutoReplyMapper.selectCount());
    }

    @Test
    public void testCreateAutoReply_subscribeExists() {
        // mock 数据（同一公众号已有关注回复）
        insertReply(ACCOUNT_ID, APP_ID, MpAutoReplyTypeEnum.SUBSCRIBE, null, "欢迎关注");
        // 准备参数
        MpAutoReplyCreateReqVO reqVO = new MpAutoReplyCreateReqVO();
        reqVO.setAccountId(ACCOUNT_ID);
        reqVO.setType(MpAutoReplyTypeEnum.SUBSCRIBE.getType())
                .setResponseMessageType(WxConsts.XmlMsgType.TEXT).setResponseContent("再次欢迎");

        // 调用，并断言异常
        assertServiceException(() -> autoReplyService.createAutoReply(reqVO), AUTO_REPLY_ADD_SUBSCRIBE_FAIL_EXISTS);
    }

    @Test
    public void testCreateAutoReply_messageTypeExists() {
        // mock 数据（同一公众号已有图片消息的回复）
        insertReply(ACCOUNT_ID, APP_ID, MpAutoReplyTypeEnum.MESSAGE, WxConsts.XmlMsgType.IMAGE, "收到图片");
        // 准备参数
        MpAutoReplyCreateReqVO reqVO = new MpAutoReplyCreateReqVO();
        reqVO.setAccountId(ACCOUNT_ID);
        reqVO.setType(MpAutoReplyTypeEnum.MESSAGE.getType()).setRequestMessageType(WxConsts.XmlMsgType.IMAGE)
                .setResponseMessageType(WxConsts.XmlMsgType.TEXT).setResponseContent("又收到图片");

        // 调用，并断言异常
        assertServiceException(() -> autoReplyService.createAutoReply(reqVO), AUTO_REPLY_ADD_MESSAGE_FAIL_EXISTS);
    }

    @Test
    public void testCreateAutoReply_textWithoutContent() {
        // 准备参数：文本回复没有内容
        MpAutoReplyCreateReqVO reqVO = new MpAutoReplyCreateReqVO();
        reqVO.setAccountId(ACCOUNT_ID);
        reqVO.setType(MpAutoReplyTypeEnum.SUBSCRIBE.getType()).setResponseMessageType(WxConsts.XmlMsgType.TEXT);

        // 调用，并断言异常
        assertThrows(ConstraintViolationException.class, () -> autoReplyService.createAutoReply(reqVO));
        // 断言：没有新增
        assertEquals(0, mpAutoReplyMapper.selectCount());
    }

    @Test
    public void testUpdateAutoReply_success() {
        // mock 数据
        MpAutoReplyDO dbAutoReply = insertKeywordReply(ACCOUNT_ID, APP_ID, "你好", MpAutoReplyMatchEnum.ALL, "旧回复");
        // 准备参数：关键字不变，只改回复内容
        MpAutoReplyUpdateReqVO reqVO = new MpAutoReplyUpdateReqVO();
        reqVO.setId(dbAutoReply.getId());
        reqVO.setType(MpAutoReplyTypeEnum.KEYWORD.getType()).setRequestKeyword("你好")
                .setRequestMatch(MpAutoReplyMatchEnum.ALL.getMatch())
                .setResponseMessageType(WxConsts.XmlMsgType.TEXT).setResponseContent("新回复");

        // 调用
        autoReplyService.updateAutoReply(reqVO);
        // 断言：与自己相同的关键字不算冲突，所属公众号不变
        MpAutoReplyDO autoReply = mpAutoReplyMapper.selectById(dbAutoReply.getId());
        assertEquals("新回复", autoReply.getResponseContent());
        assertEquals(ACCOUNT_ID, autoReply.getAccountId());
        assertEquals(APP_ID, autoReply.getAppId());
    }

    @Test
    public void testUpdateAutoReply_keywordExists() {
        // mock 数据（同一公众号的两个关键字）
        insertKeywordReply(ACCOUNT_ID, APP_ID, "你好", MpAutoReplyMatchEnum.ALL, "回复一");
        MpAutoReplyDO dbAutoReply = insertKeywordReply(ACCOUNT_ID, APP_ID, "在吗", MpAutoReplyMatchEnum.ALL, "回复二");
        // 准备参数：改成另一条已有的关键字
        MpAutoReplyUpdateReqVO reqVO = new MpAutoReplyUpdateReqVO();
        reqVO.setId(dbAutoReply.getId());
        reqVO.setType(MpAutoReplyTypeEnum.KEYWORD.getType()).setRequestKeyword("你好")
                .setRequestMatch(MpAutoReplyMatchEnum.ALL.getMatch())
                .setResponseMessageType(WxConsts.XmlMsgType.TEXT).setResponseContent("回复二");

        // 调用，并断言异常
        assertServiceException(() -> autoReplyService.updateAutoReply(reqVO), AUTO_REPLY_ADD_KEYWORD_FAIL_EXISTS);
        // 断言：关键字未被修改
        assertEquals("在吗", mpAutoReplyMapper.selectById(dbAutoReply.getId()).getRequestKeyword());
    }

    @Test
    public void testDeleteAutoReply_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> autoReplyService.deleteAutoReply(-1L), AUTO_REPLY_NOT_EXISTS);
    }

    @Test
    public void testReplyForMessage_keywordFirst() {
        // mock 数据（完全匹配的关键字、文本消息的回复、其它公众号的同名关键字）
        insertKeywordReply(ACCOUNT_ID, APP_ID, "你好", MpAutoReplyMatchEnum.ALL, "关键字回复");
        insertReply(ACCOUNT_ID, APP_ID, MpAutoReplyTypeEnum.MESSAGE, WxConsts.XmlMsgType.TEXT, "消息类型回复");
        insertKeywordReply(OTHER_ACCOUNT_ID, OTHER_APP_ID, "你好", MpAutoReplyMatchEnum.ALL, "其它公众号的回复");
        // 准备参数
        WxMpXmlMessage wxMessage = buildTextMessage("你好");
        // mock 方法（发送消息）
        WxMpXmlOutMessage outMessage = WxMpXmlOutMessage.TEXT().content("关键字回复").build();
        when(mpMessageService.sendOutMessage(any())).thenReturn(outMessage);

        // 调用
        WxMpXmlOutMessage result = autoReplyService.replyForMessage(APP_ID, wxMessage);
        // 断言：关键字回复优先于消息类型回复，并且只用当前公众号的规则
        assertSame(outMessage, result);
        MpMessageSendOutReqBO sendReqBO = captureSendOutReqBO();
        assertEquals(APP_ID, sendReqBO.getAppId());
        assertEquals("openid_01", sendReqBO.getOpenid());
        assertEquals(WxConsts.XmlMsgType.TEXT, sendReqBO.getType());
        assertEquals("关键字回复", sendReqBO.getContent());
    }

    @Test
    public void testReplyForMessage_keywordLike() {
        // mock 数据（同一关键字的完全匹配和半匹配回复、其它公众号的半匹配回复）
        // 半匹配沿用现有 SQL 的方向「配置的关键字 LIKE %粉丝的文本%」，方向是否符合业务待确认，这里只固定现状
        insertKeywordReply(ACCOUNT_ID, APP_ID, "你好呀", MpAutoReplyMatchEnum.ALL, "完全匹配回复");
        insertKeywordReply(ACCOUNT_ID, APP_ID, "你好呀", MpAutoReplyMatchEnum.LIKE, "半匹配回复");
        insertKeywordReply(OTHER_ACCOUNT_ID, OTHER_APP_ID, "你好呀", MpAutoReplyMatchEnum.LIKE, "其它公众号的回复");
        // 准备参数
        WxMpXmlMessage wxMessage = buildTextMessage("你好");

        // 调用
        autoReplyService.replyForMessage(APP_ID, wxMessage);
        // 断言：完全匹配要求关键字相等，不命中；半匹配用 LIKE 命中当前公众号的规则
        assertEquals("半匹配回复", captureSendOutReqBO().getContent());
    }

    @Test
    public void testReplyForMessage_messageType() {
        // mock 数据（关键字与粉丝发送的文本无关，另有文本消息的回复）
        insertKeywordReply(ACCOUNT_ID, APP_ID, "你好", MpAutoReplyMatchEnum.ALL, "关键字回复");
        insertReply(ACCOUNT_ID, APP_ID, MpAutoReplyTypeEnum.MESSAGE, WxConsts.XmlMsgType.TEXT, "消息类型回复");
        insertReply(ACCOUNT_ID, APP_ID, MpAutoReplyTypeEnum.MESSAGE, WxConsts.XmlMsgType.IMAGE, "图片消息的回复");
        // 准备参数
        WxMpXmlMessage wxMessage = buildTextMessage("在吗");

        // 调用
        autoReplyService.replyForMessage(APP_ID, wxMessage);
        // 断言：没有命中关键字时，按消息类型回复
        assertEquals("消息类型回复", captureSendOutReqBO().getContent());
    }

    @Test
    public void testReplyForMessage_noMatch() {
        // mock 数据（只有其它公众号的规则）
        insertKeywordReply(OTHER_ACCOUNT_ID, OTHER_APP_ID, "你好", MpAutoReplyMatchEnum.ALL, "其它公众号的回复");
        insertReply(OTHER_ACCOUNT_ID, OTHER_APP_ID, MpAutoReplyTypeEnum.MESSAGE, WxConsts.XmlMsgType.TEXT, "其它公众号的回复");
        // 准备参数
        WxMpXmlMessage wxMessage = buildTextMessage("你好");

        // 调用
        WxMpXmlOutMessage result = autoReplyService.replyForMessage(APP_ID, wxMessage);
        // 断言：不回复
        assertNull(result);
        verify(mpMessageService, never()).sendOutMessage(any());
    }

    @Test
    public void testReplyForSubscribe_configured() {
        // mock 数据（当前公众号和其它公众号各有关注回复）
        insertReply(ACCOUNT_ID, APP_ID, MpAutoReplyTypeEnum.SUBSCRIBE, null, "欢迎关注芋道");
        insertReply(OTHER_ACCOUNT_ID, OTHER_APP_ID, MpAutoReplyTypeEnum.SUBSCRIBE, null, "其它公众号的欢迎语");
        // 准备参数
        WxMpXmlMessage wxMessage = new WxMpXmlMessage();
        wxMessage.setFromUser("openid_01");

        // 调用
        autoReplyService.replyForSubscribe(APP_ID, wxMessage);
        // 断言
        MpMessageSendOutReqBO sendReqBO = captureSendOutReqBO();
        assertEquals(APP_ID, sendReqBO.getAppId());
        assertEquals("openid_01", sendReqBO.getOpenid());
        assertEquals("欢迎关注芋道", sendReqBO.getContent());
    }

    @Test
    public void testReplyForSubscribe_default() {
        // 准备参数
        WxMpXmlMessage wxMessage = new WxMpXmlMessage();
        wxMessage.setFromUser("openid_01");
        // mock 方法（公众号账号）
        when(mpAccountService.getAccountFromCache(eq(APP_ID)))
                .thenReturn(new MpAccountDO().setId(ACCOUNT_ID).setAppId(APP_ID));

        // 调用
        autoReplyService.replyForSubscribe(APP_ID, wxMessage);
        // 断言：没有配置关注回复时，用默认的文本回复，且不落库
        MpMessageSendOutReqBO sendReqBO = captureSendOutReqBO();
        assertEquals(APP_ID, sendReqBO.getAppId());
        assertEquals("openid_01", sendReqBO.getOpenid());
        assertEquals(WxConsts.XmlMsgType.TEXT, sendReqBO.getType());
        assertEquals("感谢关注", sendReqBO.getContent());
        assertEquals(0, mpAutoReplyMapper.selectCount());
    }

    private MpAutoReplyDO insertKeywordReply(Long accountId, String appId, String keyword,
                                             MpAutoReplyMatchEnum match, String content) {
        MpAutoReplyDO autoReply = new MpAutoReplyDO().setAccountId(accountId).setAppId(appId)
                .setType(MpAutoReplyTypeEnum.KEYWORD.getType())
                .setRequestKeyword(keyword).setRequestMatch(match.getMatch())
                .setResponseMessageType(WxConsts.XmlMsgType.TEXT).setResponseContent(content);
        mpAutoReplyMapper.insert(autoReply);
        return autoReply;
    }

    private MpAutoReplyDO insertReply(Long accountId, String appId, MpAutoReplyTypeEnum type,
                                      String requestMessageType, String content) {
        MpAutoReplyDO autoReply = new MpAutoReplyDO().setAccountId(accountId).setAppId(appId)
                .setType(type.getType()).setRequestMessageType(requestMessageType)
                .setResponseMessageType(WxConsts.XmlMsgType.TEXT).setResponseContent(content);
        mpAutoReplyMapper.insert(autoReply);
        return autoReply;
    }

    private static WxMpXmlMessage buildTextMessage(String content) {
        WxMpXmlMessage wxMessage = new WxMpXmlMessage();
        wxMessage.setFromUser("openid_01");
        wxMessage.setMsgType(WxConsts.XmlMsgType.TEXT);
        wxMessage.setContent(content);
        return wxMessage;
    }

    private MpMessageSendOutReqBO captureSendOutReqBO() {
        ArgumentCaptor<MpMessageSendOutReqBO> captor = ArgumentCaptor.forClass(MpMessageSendOutReqBO.class);
        verify(mpMessageService).sendOutMessage(captor.capture());
        return captor.getValue();
    }

}

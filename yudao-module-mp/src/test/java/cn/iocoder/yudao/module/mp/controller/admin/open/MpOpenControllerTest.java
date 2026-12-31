package cn.iocoder.yudao.module.mp.controller.admin.open;

import cn.hutool.core.util.ReUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mp.controller.admin.open.vo.MpOpenCheckSignatureReqVO;
import cn.iocoder.yudao.module.mp.controller.admin.open.vo.MpOpenHandleMessageReqVO;
import cn.iocoder.yudao.module.mp.dal.dataobject.account.MpAccountDO;
import cn.iocoder.yudao.module.mp.framework.mp.core.MpServiceFactory;
import cn.iocoder.yudao.module.mp.framework.mp.core.context.MpContextHolder;
import cn.iocoder.yudao.module.mp.service.account.MpAccountService;
import me.chanjar.weixin.common.util.crypto.WxCryptUtil;
import me.chanjar.weixin.mp.api.WxMpMessageRouter;
import me.chanjar.weixin.mp.api.WxMpService;
import me.chanjar.weixin.mp.api.impl.WxMpServiceImpl;
import me.chanjar.weixin.mp.bean.message.WxMpXmlMessage;
import me.chanjar.weixin.mp.bean.message.WxMpXmlOutMessage;
import me.chanjar.weixin.mp.config.impl.WxMpDefaultConfigImpl;
import me.chanjar.weixin.mp.util.crypto.WxMpCryptUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MpOpenController} 的单元测试类
 *
 * 签名校验和消息加解密用真实的 {@link WxMpServiceImpl}，只 Mock 消息路由和账号查询
 *
 * @author 芋道源码
 */
public class MpOpenControllerTest extends BaseMockitoUnitTest {

    /**
     * 公众号 appId
     */
    private static final String APP_ID = "wx_app";
    /**
     * 公众号的消息校验 Token
     */
    private static final String TOKEN = "yudao_token";
    /**
     * 消息加解密密钥，43 位
     */
    private static final String AES_KEY = "abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG";
    /**
     * 租户编号
     */
    private static final Long TENANT_ID = 9L;
    /**
     * 签名的时间戳
     */
    private static final String TIMESTAMP = "1700000000";
    /**
     * 签名的随机数
     */
    private static final String NONCE = "nonce_01";

    /**
     * 文本消息的 XML 内容
     */
    private static final String TEXT_XML = "<xml><ToUserName><![CDATA[gh_yudao]]></ToUserName>"
            + "<FromUserName><![CDATA[openid_01]]></FromUserName><CreateTime>1700000000</CreateTime>"
            + "<MsgType><![CDATA[text]]></MsgType><Content><![CDATA[你好]]></Content><MsgId>1001</MsgId></xml>";

    @InjectMocks
    private MpOpenController openController;

    @Mock
    private MpServiceFactory mpServiceFactory;
    @Mock
    private MpAccountService mpAccountService;

    @Mock
    private WxMpMessageRouter mpMessageRouter;

    /**
     * 真实的 WxMpService，用于校验签名和加解密
     */
    private WxMpService mpService;

    @BeforeEach
    public void setUp() {
        WxMpDefaultConfigImpl configStorage = new WxMpDefaultConfigImpl();
        configStorage.setAppId(APP_ID);
        configStorage.setToken(TOKEN);
        configStorage.setAesKey(AES_KEY);
        mpService = new WxMpServiceImpl();
        mpService.setWxMpConfigStorage(configStorage);
    }

    @AfterEach
    public void tearDown() {
        MpContextHolder.clear();
        TenantContextHolder.clear();
    }

    @Test
    public void testCheckSignature_success() {
        // 准备参数
        MpOpenCheckSignatureReqVO reqVO = new MpOpenCheckSignatureReqVO().setTimestamp(TIMESTAMP).setNonce(NONCE)
                .setSignature(sign(TOKEN, TIMESTAMP, NONCE)).setEchostr("echo_01");
        // mock 方法
        when(mpServiceFactory.getRequiredMpService(eq(APP_ID))).thenReturn(mpService);

        // 调用
        String result = openController.checkSignature(APP_ID, reqVO);
        // 断言：签名正确时原样返回 echostr
        assertEquals("echo_01", result);
    }

    @Test
    public void testCheckSignature_wrongToken() {
        // 准备参数：用别的 token 算出的签名
        MpOpenCheckSignatureReqVO reqVO = new MpOpenCheckSignatureReqVO().setTimestamp(TIMESTAMP).setNonce(NONCE)
                .setSignature(sign("other_token", TIMESTAMP, NONCE)).setEchostr("echo_01");
        // mock 方法
        when(mpServiceFactory.getRequiredMpService(eq(APP_ID))).thenReturn(mpService);

        // 调用
        String result = openController.checkSignature(APP_ID, reqVO);
        // 断言：不返回 echostr
        assertNotEquals("echo_01", result);
    }

    @Test
    public void testHandleMessage_plaintext() {
        // 准备参数
        MpOpenHandleMessageReqVO reqVO = new MpOpenHandleMessageReqVO().setTimestamp(TIMESTAMP).setNonce(NONCE)
                .setSignature(sign(TOKEN, TIMESTAMP, NONCE)).setOpenid("openid_01");
        // mock 方法（账号、WxMpService 和消息路由）
        mockAccount();
        when(mpServiceFactory.getRequiredMpService(eq(APP_ID))).thenReturn(mpService);
        when(mpServiceFactory.getRequiredMpMessageRouter(eq(APP_ID))).thenReturn(mpMessageRouter);
        AtomicReference<WxMpXmlMessage> inMessageRef = new AtomicReference<>();
        AtomicReference<Long> tenantIdRef = new AtomicReference<>();
        AtomicReference<String> appIdRef = new AtomicReference<>();
        when(mpMessageRouter.route(any(WxMpXmlMessage.class))).thenAnswer(invocation -> {
            inMessageRef.set(invocation.getArgument(0));
            tenantIdRef.set(TenantContextHolder.getTenantId());
            appIdRef.set(MpContextHolder.getAppId());
            return buildOutMessage();
        });

        // 调用
        String result = openController.handleMessage(APP_ID, TEXT_XML, reqVO);
        // 断言：路由拿到解析后的消息，并且处在公众号所属租户和 appId 的上下文里
        assertEquals("openid_01", inMessageRef.get().getFromUser());
        assertEquals("你好", inMessageRef.get().getContent());
        assertEquals(TENANT_ID, tenantIdRef.get());
        assertEquals(APP_ID, appIdRef.get());
        // 断言：明文返回回复
        assertTrue(result.contains("<Content><![CDATA[收到]]></Content>"), result);
        // 断言：处理完清理上下文
        assertNull(MpContextHolder.getAppId());
        assertNull(TenantContextHolder.getTenantId());
    }

    @Test
    public void testHandleMessage_noReply() {
        // 准备参数
        MpOpenHandleMessageReqVO reqVO = new MpOpenHandleMessageReqVO().setTimestamp(TIMESTAMP).setNonce(NONCE)
                .setSignature(sign(TOKEN, TIMESTAMP, NONCE)).setOpenid("openid_01");
        // mock 方法（路由没有回复）
        mockAccount();
        when(mpServiceFactory.getRequiredMpService(eq(APP_ID))).thenReturn(mpService);
        when(mpServiceFactory.getRequiredMpMessageRouter(eq(APP_ID))).thenReturn(mpMessageRouter);
        when(mpMessageRouter.route(any(WxMpXmlMessage.class))).thenReturn(null);

        // 调用
        String result = openController.handleMessage(APP_ID, TEXT_XML, reqVO);
        // 断言：没有回复时返回空串
        assertEquals("", result);
    }

    @Test
    public void testHandleMessage_wrongSignature() {
        // 准备参数：用别的 token 算出的签名
        MpOpenHandleMessageReqVO reqVO = new MpOpenHandleMessageReqVO().setTimestamp(TIMESTAMP).setNonce(NONCE)
                .setSignature(sign("other_token", TIMESTAMP, NONCE)).setOpenid("openid_01");
        // mock 方法
        mockAccount();
        when(mpServiceFactory.getRequiredMpService(eq(APP_ID))).thenReturn(mpService);

        // 调用，并断言异常
        assertThrows(IllegalArgumentException.class, () -> openController.handleMessage(APP_ID, TEXT_XML, reqVO));
        // 断言：签名不对时不进入消息路由，上下文也被清理
        verify(mpServiceFactory, never()).getRequiredMpMessageRouter(any());
        assertNull(MpContextHolder.getAppId());
        assertNull(TenantContextHolder.getTenantId());
    }

    @Test
    public void testHandleMessage_accountNotExists() {
        // 准备参数
        MpOpenHandleMessageReqVO reqVO = new MpOpenHandleMessageReqVO().setTimestamp(TIMESTAMP).setNonce(NONCE)
                .setSignature(sign(TOKEN, TIMESTAMP, NONCE)).setOpenid("openid_01");

        // 调用，并断言异常：appId 不在账号缓存里
        assertThrows(IllegalArgumentException.class, () -> openController.handleMessage(APP_ID, TEXT_XML, reqVO));
        // 断言
        verify(mpServiceFactory, never()).getRequiredMpMessageRouter(any());
    }

    @Test
    public void testHandleMessage_aes() {
        // 准备参数：用公众号的 token 和 aesKey 加密消息
        WxMpCryptUtil cryptUtil = new WxMpCryptUtil(mpService.getWxMpConfigStorage());
        WxCryptUtil.EncryptContext encryptContext = cryptUtil.encryptContext(TEXT_XML);
        String content = "<xml><ToUserName><![CDATA[gh_yudao]]></ToUserName>"
                + "<Encrypt><![CDATA[" + encryptContext.getEncrypt() + "]]></Encrypt></xml>";
        MpOpenHandleMessageReqVO reqVO = new MpOpenHandleMessageReqVO()
                .setTimestamp(encryptContext.getTimeStamp()).setNonce(encryptContext.getNonce())
                .setSignature(sign(TOKEN, encryptContext.getTimeStamp(), encryptContext.getNonce()))
                .setOpenid("openid_01")
                .setEncrypt_type(MpOpenHandleMessageReqVO.ENCRYPT_TYPE_AES)
                .setMsg_signature(encryptContext.getSignature());
        // mock 方法（账号、WxMpService 和消息路由）
        mockAccount();
        when(mpServiceFactory.getRequiredMpService(eq(APP_ID))).thenReturn(mpService);
        when(mpServiceFactory.getRequiredMpMessageRouter(eq(APP_ID))).thenReturn(mpMessageRouter);
        AtomicReference<WxMpXmlMessage> inMessageRef = new AtomicReference<>();
        when(mpMessageRouter.route(any(WxMpXmlMessage.class))).thenAnswer(invocation -> {
            inMessageRef.set(invocation.getArgument(0));
            return buildOutMessage();
        });

        // 调用
        String result = openController.handleMessage(APP_ID, content, reqVO);
        // 断言：路由拿到解密后的消息
        assertEquals("openid_01", inMessageRef.get().getFromUser());
        assertEquals("你好", inMessageRef.get().getContent());
        // 断言：回复是加密的，用同一组密钥能解出原文
        assertFalse(result.contains("收到"), result);
        String replyXml = cryptUtil.decryptXml(ReUtil.getGroup1("<MsgSignature><!\\[CDATA\\[(.*?)]]></MsgSignature>", result),
                ReUtil.getGroup1("<TimeStamp>(.*?)</TimeStamp>", result),
                ReUtil.getGroup1("<Nonce><!\\[CDATA\\[(.*?)]]></Nonce>", result), result);
        assertTrue(replyXml.contains("<Content><![CDATA[收到]]></Content>"), replyXml);
    }

    @Test
    public void testHandleMessage_aesWrongMsgSignature() {
        // 准备参数：消息体的签名不对
        WxMpCryptUtil cryptUtil = new WxMpCryptUtil(mpService.getWxMpConfigStorage());
        WxCryptUtil.EncryptContext encryptContext = cryptUtil.encryptContext(TEXT_XML);
        String content = "<xml><ToUserName><![CDATA[gh_yudao]]></ToUserName>"
                + "<Encrypt><![CDATA[" + encryptContext.getEncrypt() + "]]></Encrypt></xml>";
        MpOpenHandleMessageReqVO reqVO = new MpOpenHandleMessageReqVO()
                .setTimestamp(encryptContext.getTimeStamp()).setNonce(encryptContext.getNonce())
                .setSignature(sign(TOKEN, encryptContext.getTimeStamp(), encryptContext.getNonce()))
                .setOpenid("openid_01")
                .setEncrypt_type(MpOpenHandleMessageReqVO.ENCRYPT_TYPE_AES)
                .setMsg_signature("wrong_signature");
        // mock 方法
        mockAccount();
        when(mpServiceFactory.getRequiredMpService(eq(APP_ID))).thenReturn(mpService);

        // 调用，并断言异常
        assertThrows(RuntimeException.class, () -> openController.handleMessage(APP_ID, content, reqVO));
        // 断言：不进入消息路由
        verify(mpServiceFactory, never()).getRequiredMpMessageRouter(any());
    }

    private void mockAccount() {
        MpAccountDO account = new MpAccountDO().setId(1L).setAppId(APP_ID);
        account.setTenantId(TENANT_ID);
        when(mpAccountService.getAccountFromCache(eq(APP_ID))).thenReturn(account);
    }

    private static WxMpXmlOutMessage buildOutMessage() {
        return WxMpXmlOutMessage.TEXT().content("收到").fromUser("gh_yudao").toUser("openid_01").build();
    }

    /**
     * 按公众号平台的规则计算签名：token、timestamp、nonce 字典序排序后拼接，再做 SHA1
     */
    private static String sign(String token, String timestamp, String nonce) {
        String[] values = {token, timestamp, nonce};
        Arrays.sort(values);
        return DigestUtil.sha1Hex(String.join("", values));
    }

}

package cn.iocoder.yudao.module.ai.service.channel;

import cn.hutool.core.io.IoUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.channel.vo.AiChannelCheckRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.channel.vo.AiChannelPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.channel.vo.AiChannelRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.channel.vo.AiChannelSaveReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.channel.AiChannelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.channel.config.AiMailChannelConfig;
import cn.iocoder.yudao.module.ai.dal.dataobject.channel.config.AiWebhookChannelConfig;
import cn.iocoder.yudao.module.ai.dal.mysql.channel.AiChannelMapper;
import cn.iocoder.yudao.module.ai.enums.channel.AiChannelTypeEnum;
import cn.iocoder.yudao.module.ai.service.channel.sender.dingtalk.AiDingTalkChannelSender;
import cn.iocoder.yudao.module.ai.service.channel.sender.feishu.AiFeishuChannelSender;
import cn.iocoder.yudao.module.ai.service.channel.sender.mail.AiMailChannelSender;
import cn.iocoder.yudao.module.ai.service.channel.sender.wecom.AiWeComChannelSender;
import tools.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import javax.sql.DataSource;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiChannelServiceImpl} 的单元测试：覆盖归属校验、凭证配置整体保存、检测、推送
 *
 * @author 芋道源码
 */
@Import({AiChannelServiceImpl.class, AiFeishuChannelSender.class, AiDingTalkChannelSender.class,
        AiWeComChannelSender.class, AiMailChannelSender.class})
public class AiChannelServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;

    @Resource
    private AiChannelServiceImpl channelService;

    @Resource
    private AiChannelMapper channelMapper;
    @Resource
    private DataSource dataSource;

    private HttpServer server;
    private String baseUrl;
    /**
     * 本机 Webhook 服务收到的报文
     */
    private final List<String> requestBodies = new CopyOnWriteArrayList<>();
    private volatile String responseBody;

    @BeforeEach
    public void setUp() throws Exception {
        responseBody = "{\"errcode\":0,\"errmsg\":\"ok\"}";
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requestBodies.add(new String(IoUtil.readBytes(exchange.getRequestBody(), false), StandardCharsets.UTF_8));
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    public void tearDown() {
        server.stop(0);
    }

    private String webhookUrl() {
        return baseUrl + "/robot/send?access_token=0123456789abcdef";
    }

    private AiChannelSaveReqVO dingTalkReqVO(String name) {
        Map<String, Object> config = new HashMap<>();
        config.put("webhookUrl", webhookUrl());
        config.put("secret", "SEC0123456789abcdef");
        AiChannelSaveReqVO reqVO = new AiChannelSaveReqVO();
        reqVO.setName(name);
        reqVO.setType(AiChannelTypeEnum.DING_TALK.getType());
        reqVO.setConfig(config);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setRemark("备注");
        return reqVO;
    }

    private static AiWebhookChannelConfig getWebhookConfig(AiChannelDO channel) {
        return assertInstanceOf(AiWebhookChannelConfig.class, channel.getConfig());
    }

    private static AiMailChannelConfig getMailConfig(AiChannelDO channel) {
        return assertInstanceOf(AiMailChannelConfig.class, channel.getConfig());
    }

    /**
     * 用 JDBC 读取库里保存的凭证配置 JSON，绕过 TypeHandler
     */
    private String selectRawConfig(Long id) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT config FROM ai_channel WHERE id = ?")) {
            statement.setLong(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getString(1);
            }
        }
    }

    /**
     * 用 JDBC 直接写入凭证配置 JSON，模拟已有的库记录
     */
    private void updateRawConfig(Long id, String config) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("UPDATE ai_channel SET config = ? WHERE id = ?")) {
            statement.setString(1, config);
            statement.setLong(2, id);
            assertEquals(1, statement.executeUpdate());
        }
    }

    private AiChannelSaveReqVO mailReqVO(String name) {
        Map<String, Object> config = new HashMap<>();
        config.put("host", "smtp.example.com");
        config.put("port", 465);
        config.put("username", "bot@example.com");
        config.put("password", "mail-password-1");
        config.put("sslEnable", true);
        config.put("receivers", Collections.singletonList("a@example.com"));
        AiChannelSaveReqVO reqVO = new AiChannelSaveReqVO();
        reqVO.setName(name);
        reqVO.setType(AiChannelTypeEnum.MAIL.getType());
        reqVO.setConfig(config);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return reqVO;
    }

    // ========== 创建 ==========

    @Test
    public void testCreateChannelMy() {
        // 准备参数：请求里的编号不生效，由数据库生成
        AiChannelSaveReqVO reqVO = dingTalkReqVO("研发群");
        reqVO.setId(-100L);

        // 调用
        Long id = channelService.createChannelMy(reqVO, USER_ID);
        // 断言
        assertNotEquals(-100L, id);
        AiChannelDO channel = channelMapper.selectById(id);
        assertEquals("研发群", channel.getName());
        assertEquals(AiChannelTypeEnum.DING_TALK.getType(), channel.getType());
        assertEquals(webhookUrl(), getWebhookConfig(channel).getWebhookUrl());
        assertEquals("SEC0123456789abcdef", getWebhookConfig(channel).getSecret());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), channel.getStatus());
        assertEquals(USER_ID, channel.getUserId());
        assertEquals("备注", channel.getRemark());
        // 创建不会发起请求
        assertTrue(requestBodies.isEmpty());
    }

    @Test
    public void testCreateChannelMy_invalid() {
        // 同一用户下名称唯一；不同用户可以同名
        channelService.createChannelMy(dingTalkReqVO("研发群"), USER_ID);
        assertServiceException(() -> channelService.createChannelMy(dingTalkReqVO("研发群"), USER_ID),
                CHANNEL_NAME_DUPLICATE, "研发群");
        assertNotNull(channelService.createChannelMy(dingTalkReqVO("研发群"), OTHER_USER_ID));

        // 凭证不正确
        AiChannelSaveReqVO reqVO = dingTalkReqVO("没有地址");
        reqVO.getConfig().put("webhookUrl", null);
        assertServiceException(() -> channelService.createChannelMy(reqVO, USER_ID),
                CHANNEL_CONFIG_INVALID, "Webhook 地址不能为空");
        AiChannelSaveReqVO mailReqVO = mailReqVO("没有密码");
        mailReqVO.getConfig().put("password", null);
        assertServiceException(() -> channelService.createChannelMy(mailReqVO, USER_ID),
                CHANNEL_CONFIG_INVALID, "SMTP 密码不能为空");

        // 参数校验
        AiChannelSaveReqVO blank = dingTalkReqVO(" ");
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(blank));
        AiChannelSaveReqVO badType = dingTalkReqVO("类型不对");
        badType.setType(9);
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(badType));
        AiChannelSaveReqVO noConfig = dingTalkReqVO("没有凭证");
        noConfig.setConfig(null);
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(noConfig));
    }

    // ========== 更新 ==========

    @Test
    public void testUpdateChannelMy_success() {
        // mock 数据
        Long id = channelService.createChannelMy(dingTalkReqVO("研发群"), USER_ID);
        // 准备参数：整体提交新的凭证配置；备注置空
        AiChannelSaveReqVO updateReqVO = dingTalkReqVO("研发群-改名");
        updateReqVO.setId(id);
        updateReqVO.getConfig().put("webhookUrl", baseUrl + "/robot/send?access_token=new-token");
        updateReqVO.getConfig().put("secret", "SEC-new");
        updateReqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());
        updateReqVO.setRemark(null);

        // 调用
        channelService.updateChannelMy(updateReqVO, USER_ID);
        // 断言
        AiChannelDO channel = channelMapper.selectById(id);
        assertEquals("研发群-改名", channel.getName());
        assertEquals(baseUrl + "/robot/send?access_token=new-token", getWebhookConfig(channel).getWebhookUrl());
        assertEquals("SEC-new", getWebhookConfig(channel).getSecret());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), channel.getStatus());
        assertNull(channel.getRemark());
    }

    @Test
    public void testUpdateChannelMy_webhookNoBackfill() {
        // mock 数据
        Long id = channelService.createChannelMy(dingTalkReqVO("研发群"), USER_ID);
        // 准备参数：地址为空
        AiChannelSaveReqVO updateReqVO = dingTalkReqVO("研发群");
        updateReqVO.setId(id);
        updateReqVO.getConfig().put("webhookUrl", null);

        // 调用，并断言异常：不沿用已保存的地址
        assertServiceException(() -> channelService.updateChannelMy(updateReqVO, USER_ID),
                CHANNEL_CONFIG_INVALID, "Webhook 地址不能为空");
        // 断言：凭证未被修改
        assertEquals(webhookUrl(), getWebhookConfig(channelMapper.selectById(id)).getWebhookUrl());

        // 准备参数：加签密钥为空表示清空
        updateReqVO.getConfig().put("webhookUrl", webhookUrl());
        updateReqVO.getConfig().put("secret", "");
        // 调用
        channelService.updateChannelMy(updateReqVO, USER_ID);
        // 断言：不沿用已保存的密钥
        AiChannelDO channel = channelMapper.selectById(id);
        assertEquals(webhookUrl(), getWebhookConfig(channel).getWebhookUrl());
        assertNull(getWebhookConfig(channel).getSecret());
    }

    @Test
    public void testUpdateChannelMy_mailPasswordNoBackfill() {
        // mock 数据
        Long id = channelService.createChannelMy(mailReqVO("邮件通知"), USER_ID);
        // 准备参数：密码为空
        AiChannelSaveReqVO updateReqVO = mailReqVO("邮件通知");
        updateReqVO.setId(id);
        updateReqVO.getConfig().put("password", "");

        // 调用，并断言异常：不沿用已保存的密码
        assertServiceException(() -> channelService.updateChannelMy(updateReqVO, USER_ID),
                CHANNEL_CONFIG_INVALID, "SMTP 密码不能为空");
        // 断言：凭证未被修改
        assertEquals("mail-password-1", getMailConfig(channelMapper.selectById(id)).getPassword());

        // 准备参数：形如脱敏值的密码也按提交的原样保存
        updateReqVO.getConfig().put("host", "smtp.other.com");
        updateReqVO.getConfig().put("password", "mai******rd-1");
        // 调用
        channelService.updateChannelMy(updateReqVO, USER_ID);
        // 断言
        AiChannelDO channel = channelMapper.selectById(id);
        assertEquals("smtp.other.com", getMailConfig(channel).getHost());
        assertEquals("mai******rd-1", getMailConfig(channel).getPassword());
    }

    @Test
    public void testUpdateChannelMy_invalid() {
        Long id = channelService.createChannelMy(dingTalkReqVO("研发群"), USER_ID);
        channelService.createChannelMy(dingTalkReqVO("运维群"), USER_ID);

        // 不存在、不是自己的
        AiChannelSaveReqVO notExists = dingTalkReqVO("研发群");
        notExists.setId(-1L);
        assertServiceException(() -> channelService.updateChannelMy(notExists, USER_ID), CHANNEL_NOT_EXISTS);
        AiChannelSaveReqVO updateReqVO = dingTalkReqVO("研发群");
        updateReqVO.setId(id);
        assertServiceException(() -> channelService.updateChannelMy(updateReqVO, OTHER_USER_ID), CHANNEL_NOT_OWNER);

        // 类型不能修改
        AiChannelSaveReqVO typeChanged = mailReqVO("研发群");
        typeChanged.setId(id);
        assertServiceException(() -> channelService.updateChannelMy(typeChanged, USER_ID),
                CHANNEL_CONFIG_INVALID, "渠道类型创建后不能修改");

        // 改成已有的名称
        AiChannelSaveReqVO duplicate = dingTalkReqVO("运维群");
        duplicate.setId(id);
        assertServiceException(() -> channelService.updateChannelMy(duplicate, USER_ID),
                CHANNEL_NAME_DUPLICATE, "运维群");
    }

    // ========== 凭证配置分型 ==========

    @Test
    public void testCreateChannelMy_configByType() throws Exception {
        // 准备参数：混入其它类型的字段
        AiChannelSaveReqVO reqVO = dingTalkReqVO("研发群");
        reqVO.getConfig().put("host", "smtp.example.com");
        reqVO.getConfig().put("password", "mail-password-1");
        AiChannelSaveReqVO mailReqVO = mailReqVO("邮件通知");
        mailReqVO.getConfig().put("webhookUrl", webhookUrl());

        // 调用
        Long id = channelService.createChannelMy(reqVO, USER_ID);
        Long mailId = channelService.createChannelMy(mailReqVO, USER_ID);
        // 断言：按渠道类型只保存本类型的字段；库里是扁平 JSON，不带类型字段
        assertEquals(JsonUtils.parseTree("{\"webhookUrl\":\"" + webhookUrl() + "\",\"secret\":\"SEC0123456789abcdef\"}"),
                JsonUtils.parseTree(selectRawConfig(id)));
        String mailJson = selectRawConfig(mailId);
        assertFalse(mailJson.contains("webhookUrl"));
        assertFalse(mailJson.contains("@class"));
        // 断言：读取时得到对应的配置类
        assertEquals("SEC0123456789abcdef", getWebhookConfig(channelMapper.selectById(id)).getSecret());
        AiMailChannelConfig mailConfig = getMailConfig(channelMapper.selectById(mailId));
        assertEquals("smtp.example.com", mailConfig.getHost());
        assertEquals(465, mailConfig.getPort());
        assertEquals("mail-password-1", mailConfig.getPassword());
        assertEquals(Collections.singletonList("a@example.com"), mailConfig.getReceivers());
        // 断言：详情回显仍是扁平的配置
        JsonNode config = JsonUtils.parseTree(JsonUtils.toJsonString(
                BeanUtils.toBean(channelMapper.selectById(id), AiChannelRespVO.class))).get("config");
        assertEquals(JsonUtils.parseTree("{\"webhookUrl\":\"" + webhookUrl() + "\",\"secret\":\"SEC0123456789abcdef\"}"), config);
    }

    @Test
    public void testCreateChannelMy_forgedConfigType() throws Exception {
        // 准备参数：钉钉渠道伪造任意类型信息
        AiChannelSaveReqVO reqVO = dingTalkReqVO("研发群");
        reqVO.getConfig().put("@class", "com.sun.rowset.JdbcRowSetImpl");
        reqVO.getConfig().put("dataSourceName", "ldap://127.0.0.1:1389/evil");
        // 准备参数：邮件渠道提交 Webhook 的配置，并伪造成 Webhook 配置类
        AiChannelSaveReqVO mailReqVO = dingTalkReqVO("邮件通知");
        mailReqVO.setType(AiChannelTypeEnum.MAIL.getType());
        mailReqVO.getConfig().put("@class", AiWebhookChannelConfig.class.getName());

        // 调用，并断言：忽略类型信息，按渠道类型保存
        Long id = channelService.createChannelMy(reqVO, USER_ID);
        assertEquals(JsonUtils.parseTree("{\"webhookUrl\":\"" + webhookUrl() + "\",\"secret\":\"SEC0123456789abcdef\"}"),
                JsonUtils.parseTree(selectRawConfig(id)));
        getWebhookConfig(channelMapper.selectById(id));
        // 调用，并断言异常：仍按邮件校验
        assertServiceException(() -> channelService.createChannelMy(mailReqVO, USER_ID),
                CHANNEL_CONFIG_INVALID, "SMTP 主机不能为空");
        assertServiceException(() -> channelService.testChannel(mailReqVO, USER_ID),
                CHANNEL_CONFIG_INVALID, "SMTP 主机不能为空");
        assertTrue(requestBodies.isEmpty());
    }

    @Test
    public void testGetChannel_legacyJson() throws Exception {
        // mock 数据：已有的库记录，凭证配置是不带类型字段的扁平 JSON
        Long id = channelService.createChannelMy(dingTalkReqVO("研发群"), USER_ID);
        Long mailId = channelService.createChannelMy(mailReqVO("邮件通知"), USER_ID);
        updateRawConfig(id, "{\"webhookUrl\":\"" + webhookUrl() + "\",\"secret\":\"SEC-old\"}");
        updateRawConfig(mailId, "{\"host\":\"smtp.old.com\",\"port\":25,\"username\":\"old@example.com\","
                + "\"password\":\"old-password\",\"sslEnable\":false,\"receivers\":[\"b@example.com\"]}");

        // 调用，并断言：按字段推断配置类
        AiWebhookChannelConfig config = getWebhookConfig(channelService.getChannel(id));
        assertEquals(webhookUrl(), config.getWebhookUrl());
        assertEquals("SEC-old", config.getSecret());
        AiMailChannelConfig mailConfig = getMailConfig(channelService.getChannel(mailId));
        assertEquals("smtp.old.com", mailConfig.getHost());
        assertEquals(25, mailConfig.getPort());
        assertEquals("old-password", mailConfig.getPassword());
        assertFalse(mailConfig.getSslEnable());
        assertEquals(Collections.singletonList("b@example.com"), mailConfig.getReceivers());
        // 调用，并断言：旧记录可以直接检测
        assertTrue(channelService.checkChannelMy(id, USER_ID).getSuccess());
        assertEquals(1, requestBodies.size());
    }

    @Test
    public void testCheckChannelMy_configMismatch() throws Exception {
        // mock 数据：钉钉渠道存了邮件的配置；另一条的配置推断不出类型
        Long id = channelService.createChannelMy(dingTalkReqVO("研发群"), USER_ID);
        Long unknownId = channelService.createChannelMy(dingTalkReqVO("运维群"), USER_ID);
        updateRawConfig(id, "{\"host\":\"smtp.example.com\",\"password\":\"mail-password-1\"}");
        updateRawConfig(unknownId, "{\"foo\":\"bar\"}");

        // 断言：推断不出时为空，不影响列表查询
        assertNull(channelService.getChannel(unknownId).getConfig());
        assertEquals(2, channelService.getChannelPage(new AiChannelPageReqVO().setUserId(USER_ID)).getTotal());
        // 调用，并断言异常：不按错误的配置检测、推送
        assertServiceException(() -> channelService.checkChannelMy(id, USER_ID),
                CHANNEL_CONFIG_INVALID, "凭证配置与渠道类型不匹配");
        assertServiceException(() -> channelService.sendChannelMessage(unknownId, USER_ID, null, "内容"),
                CHANNEL_CONFIG_INVALID, "凭证配置与渠道类型不匹配");
        assertTrue(requestBodies.isEmpty());
    }

    // ========== 状态、删除 ==========

    @Test
    public void testUpdateChannelStatusAndDelete() {
        Long id = channelService.createChannelMy(dingTalkReqVO("研发群"), USER_ID);

        // 只有所有者能启停、删除
        assertServiceException(() -> channelService.updateChannelStatusMy(id,
                CommonStatusEnum.DISABLE.getStatus(), OTHER_USER_ID), CHANNEL_NOT_OWNER);
        assertServiceException(() -> channelService.deleteChannelMy(id, OTHER_USER_ID), CHANNEL_NOT_OWNER);

        channelService.updateChannelStatusMy(id, CommonStatusEnum.DISABLE.getStatus(), USER_ID);
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), channelMapper.selectById(id).getStatus());
        assertTrue(channelService.getUsableChannelList(USER_ID).isEmpty());

        // 控制台启停：不校验所有者
        channelService.updateChannelStatus(id, CommonStatusEnum.ENABLE.getStatus());
        assertEquals(1, channelService.getUsableChannelList(USER_ID).size());
        assertTrue(channelService.getUsableChannelList(OTHER_USER_ID).isEmpty());
        assertServiceException(() -> channelService.updateChannelStatus(-1L,
                CommonStatusEnum.ENABLE.getStatus()), CHANNEL_NOT_EXISTS);

        channelService.deleteChannelMy(id, USER_ID);
        assertNull(channelMapper.selectById(id));
        assertServiceException(() -> channelService.deleteChannelMy(id, USER_ID), CHANNEL_NOT_EXISTS);
    }

    @Test
    public void testGetChannelPage() {
        channelService.createChannelMy(dingTalkReqVO("研发群"), USER_ID);
        channelService.createChannelMy(mailReqVO("邮件通知"), USER_ID);
        channelService.createChannelMy(dingTalkReqVO("别人的群"), OTHER_USER_ID);

        AiChannelPageReqVO pageReqVO = new AiChannelPageReqVO();
        assertEquals(3, channelService.getChannelPage(pageReqVO).getTotal());
        pageReqVO.setUserId(USER_ID);
        assertEquals(2, channelService.getChannelPage(pageReqVO).getTotal());
        pageReqVO.setType(AiChannelTypeEnum.MAIL.getType());
        PageResult<AiChannelDO> pageResult = channelService.getChannelPage(pageReqVO);
        assertEquals(1, pageResult.getTotal());
        assertEquals("邮件通知", pageResult.getList().get(0).getName());
        pageReqVO.setType(null);
        pageReqVO.setName("研发");
        assertEquals(1, channelService.getChannelPage(pageReqVO).getTotal());
    }

    // ========== 检测 ==========

    @Test
    public void testCheckChannelMy() {
        Long id = channelService.createChannelMy(dingTalkReqVO("研发群"), USER_ID);
        assertServiceException(() -> channelService.checkChannelMy(id, OTHER_USER_ID), CHANNEL_NOT_OWNER);

        // 健康
        AiChannelCheckRespVO respVO = channelService.checkChannelMy(id, USER_ID);
        assertTrue(respVO.getSuccess());
        assertEquals("errcode 0 · ok", respVO.getMessage());
        assertEquals(1, requestBodies.size());
        assertEquals("渠道「研发群」连接检测：这是一条测试消息",
                JsonUtils.parseTree(requestBodies.get(0)).get("text").get("content").asText());

        // 异常
        responseBody = "{\"errcode\":310000,\"errmsg\":\"sign not match\"}";
        respVO = channelService.checkChannelMy(id, USER_ID);
        assertFalse(respVO.getSuccess());
        assertEquals("errcode 310000 · sign not match", respVO.getMessage());
    }

    @Test
    public void testCheckChannelMy_senderNotExists() {
        // mock 数据：渠道类型没有对应的发送器
        AiWebhookChannelConfig config = new AiWebhookChannelConfig();
        config.setWebhookUrl(webhookUrl());
        AiChannelDO channel = new AiChannelDO().setName("未知渠道").setType(99).setConfig(config)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setUserId(USER_ID);
        channelMapper.insert(channel);

        // 调用，并断言异常
        assertServiceException(() -> channelService.checkChannelMy(channel.getId(), USER_ID),
                CHANNEL_CONFIG_INVALID, "不支持的渠道类型");
        assertServiceException(() -> channelService.sendChannelMessage(channel.getId(), USER_ID, null, "内容"),
                CHANNEL_CONFIG_INVALID, "不支持的渠道类型");
        // 断言：没有发起请求
        assertTrue(requestBodies.isEmpty());
    }

    @Test
    public void testTestChannel() {
        // 新建时：按表单凭证检测，不保存
        AiChannelCheckRespVO respVO = channelService.testChannel(dingTalkReqVO("研发群"), USER_ID);
        assertTrue(respVO.getSuccess());
        assertEquals(1, requestBodies.size());
        assertEquals(0, channelMapper.selectCount());

        // 编辑时：使用表单里的完整凭证配置
        Long id = channelService.createChannelMy(dingTalkReqVO("研发群"), USER_ID);
        AiChannelSaveReqVO reqVO = dingTalkReqVO("研发群");
        reqVO.setId(id);
        respVO = channelService.testChannel(reqVO, USER_ID);
        assertTrue(respVO.getSuccess());
        assertEquals(2, requestBodies.size());

        // 别人的渠道：不能借编号检测
        assertServiceException(() -> channelService.testChannel(reqVO, OTHER_USER_ID), CHANNEL_NOT_OWNER);
        assertEquals(2, requestBodies.size());

        // 凭证不正确时不发起请求
        AiChannelSaveReqVO invalid = dingTalkReqVO("研发群");
        invalid.getConfig().put("webhookUrl", "ftp://example.com/hook");
        assertServiceException(() -> channelService.testChannel(invalid, USER_ID),
                CHANNEL_CONFIG_INVALID, "Webhook 地址只支持 http / https");
        assertEquals(2, requestBodies.size());
    }

    @Test
    public void testTestChannel_editInvalid() {
        // mock 数据
        Long dingTalkId = channelService.createChannelMy(dingTalkReqVO("研发群"), USER_ID);
        Long mailId = channelService.createChannelMy(mailReqVO("邮件通知"), USER_ID);
        // 准备参数：编辑钉钉渠道，提交的类型却是企业微信
        AiChannelSaveReqVO typeChanged = dingTalkReqVO("研发群");
        typeChanged.setId(dingTalkId);
        typeChanged.setType(AiChannelTypeEnum.WE_COM.getType());
        // 准备参数：编辑邮件渠道，密码为空
        AiChannelSaveReqVO noPassword = mailReqVO("邮件通知");
        noPassword.setId(mailId);
        noPassword.getConfig().put("password", null);

        // 调用，并断言异常
        assertServiceException(() -> channelService.testChannel(typeChanged, USER_ID),
                CHANNEL_CONFIG_INVALID, "渠道类型创建后不能修改");
        assertServiceException(() -> channelService.testChannel(noPassword, USER_ID),
                CHANNEL_CONFIG_INVALID, "SMTP 密码不能为空");
        // 断言：没有发起请求
        assertTrue(requestBodies.isEmpty());
    }

    // ========== 推送 ==========

    @Test
    public void testSendChannelMessage() {
        Long id = channelService.createChannelMy(dingTalkReqVO("研发群"), USER_ID);

        channelService.sendChannelMessage(id, USER_ID, "日报", "今日完成 3 项");
        assertEquals(1, requestBodies.size());
        assertEquals("日报\n\n今日完成 3 项",
                JsonUtils.parseTree(requestBodies.get(0)).get("text").get("content").asText());
    }

    @Test
    public void testSendChannelMessage_fail() {
        Long id = channelService.createChannelMy(dingTalkReqVO("研发群"), USER_ID);

        // 不存在、不是自己的
        assertServiceException(() -> channelService.sendChannelMessage(-1L, USER_ID, null, "内容"), CHANNEL_NOT_EXISTS);
        assertServiceException(() -> channelService.sendChannelMessage(id, OTHER_USER_ID, null, "内容"), CHANNEL_NOT_OWNER);

        // 渠道返回失败
        responseBody = "{\"errcode\":310000,\"errmsg\":\"keywords not in content\"}";
        assertServiceException(() -> channelService.sendChannelMessage(id, USER_ID, null, "内容"),
                CHANNEL_SEND_FAIL, "研发群", "errcode 310000 · keywords not in content");
        assertEquals(1, requestBodies.size());

        // 已停用：不发起请求
        channelService.updateChannelStatusMy(id, CommonStatusEnum.DISABLE.getStatus(), USER_ID);
        assertServiceException(() -> channelService.sendChannelMessage(id, USER_ID, null, "内容"),
                CHANNEL_DISABLE, "研发群");
        assertEquals(1, requestBodies.size());
    }

}

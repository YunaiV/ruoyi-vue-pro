package cn.iocoder.yudao.module.iot.service.alert;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.controller.admin.alert.vo.config.IotAlertConfigSaveReqVO;
import cn.iocoder.yudao.module.iot.dal.dataobject.alert.IotAlertConfigDO;
import cn.iocoder.yudao.module.iot.dal.mysql.alert.IotAlertConfigMapper;
import cn.iocoder.yudao.module.iot.enums.alert.IotAlertReceiveTypeEnum;
import cn.iocoder.yudao.module.iot.service.rule.scene.IotSceneRuleService;
import cn.iocoder.yudao.module.system.api.mail.MailSendApi;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.sms.SmsSendApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.ALERT_CONFIG_SMS_TEMPLATE_REQUIRED;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.MAIL_TEMPLATE_DISABLE;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.NOTIFY_TEMPLATE_NOT_EXISTS;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.SMS_TEMPLATE_DISABLE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link IotAlertConfigServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class IotAlertConfigServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private IotAlertConfigServiceImpl alertConfigService;

    @Mock
    private IotAlertConfigMapper alertConfigMapper;
    @Mock
    private IotSceneRuleService sceneRuleService;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private SmsSendApi smsSendApi;
    @Mock
    private MailSendApi mailSendApi;
    @Mock
    private NotifyMessageSendApi notifyMessageSendApi;

    @Test
    public void testCreateAlertConfig_success() {
        // 准备参数
        Long id = randomLongId();
        IotAlertConfigSaveReqVO reqVO = randomSaveReqVO(null, IotAlertReceiveTypeEnum.SMS.getType(),
                IotAlertReceiveTypeEnum.MAIL.getType(), IotAlertReceiveTypeEnum.NOTIFY.getType());
        // mock 方法
        when(alertConfigMapper.insert(any(IotAlertConfigDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, IotAlertConfigDO.class).setId(id);
            return 1;
        });

        // 调用
        Long result = alertConfigService.createAlertConfig(reqVO);
        // 断言
        assertEquals(id, result);
        verify(smsSendApi).validateSmsTemplateEnabled(eq(reqVO.getSmsTemplateCode()));
        verify(mailSendApi).validateMailTemplateEnabled(eq(reqVO.getMailTemplateCode()));
        verify(notifyMessageSendApi).validateNotifyTemplateEnabled(eq(reqVO.getNotifyTemplateCode()));
    }

    @Test
    public void testCreateAlertConfig_smsTemplateRequired() {
        // 准备参数
        IotAlertConfigSaveReqVO reqVO = randomSaveReqVO(null, IotAlertReceiveTypeEnum.SMS.getType());
        reqVO.setSmsTemplateCode(null);

        // 调用，并断言异常
        assertServiceException(() -> alertConfigService.createAlertConfig(reqVO),
                ALERT_CONFIG_SMS_TEMPLATE_REQUIRED);
        // 断言：没有查询模板，没有新增
        verifyNoInteractions(smsSendApi);
        verify(alertConfigMapper, never()).insert(any(IotAlertConfigDO.class));
    }

    @Test
    public void testCreateAlertConfig_smsTemplateDisable() {
        // 准备参数
        IotAlertConfigSaveReqVO reqVO = randomSaveReqVO(null, IotAlertReceiveTypeEnum.SMS.getType());
        // mock 方法
        doThrow(exception(SMS_TEMPLATE_DISABLE, "告警短信"))
                .when(smsSendApi).validateSmsTemplateEnabled(eq(reqVO.getSmsTemplateCode()));

        // 调用，并断言异常
        assertServiceException(() -> alertConfigService.createAlertConfig(reqVO),
                SMS_TEMPLATE_DISABLE, "告警短信");
        // 断言：没有新增
        verify(alertConfigMapper, never()).insert(any(IotAlertConfigDO.class));
    }

    @Test
    public void testUpdateAlertConfig_mailTemplateDisableAndUnchanged() {
        // 准备参数
        Long id = randomLongId();
        IotAlertConfigSaveReqVO reqVO = randomSaveReqVO(id, IotAlertReceiveTypeEnum.MAIL.getType());
        // mock 方法（已有配置与参数的模板相同）
        when(alertConfigMapper.selectById(eq(id))).thenReturn(BeanUtils.toBean(reqVO, IotAlertConfigDO.class));
        // mock 方法（邮件模版已停用）
        doThrow(exception(MAIL_TEMPLATE_DISABLE, "告警邮件"))
                .when(mailSendApi).validateMailTemplateEnabled(eq(reqVO.getMailTemplateCode()));

        // 调用，并断言异常
        assertServiceException(() -> alertConfigService.updateAlertConfig(reqVO),
                MAIL_TEMPLATE_DISABLE, "告警邮件");
        // 断言：没有更新
        verify(alertConfigMapper, never()).updateById(any(IotAlertConfigDO.class));
    }

    @Test
    public void testUpdateAlertConfig_notifyTemplateNotExists() {
        // 准备参数
        Long id = randomLongId();
        IotAlertConfigSaveReqVO reqVO = randomSaveReqVO(id, IotAlertReceiveTypeEnum.NOTIFY.getType());
        // mock 方法（告警配置）
        when(alertConfigMapper.selectById(eq(id))).thenReturn(BeanUtils.toBean(reqVO, IotAlertConfigDO.class));
        // mock 方法（站内信模版不存在）
        doThrow(exception(NOTIFY_TEMPLATE_NOT_EXISTS))
                .when(notifyMessageSendApi).validateNotifyTemplateEnabled(eq(reqVO.getNotifyTemplateCode()));

        // 调用，并断言异常
        assertServiceException(() -> alertConfigService.updateAlertConfig(reqVO), NOTIFY_TEMPLATE_NOT_EXISTS);
        // 断言：没有更新
        verify(alertConfigMapper, never()).updateById(any(IotAlertConfigDO.class));
    }

    @Test
    public void testUpdateAlertConfig_ignoreUnselectedTemplate() {
        // 准备参数：只选择短信，邮件、站内信模板编码仍有值
        Long id = randomLongId();
        IotAlertConfigSaveReqVO reqVO = randomSaveReqVO(id, IotAlertReceiveTypeEnum.SMS.getType());
        // mock 方法
        when(alertConfigMapper.selectById(eq(id))).thenReturn(BeanUtils.toBean(reqVO, IotAlertConfigDO.class));

        // 调用
        alertConfigService.updateAlertConfig(reqVO);
        // 断言
        verify(smsSendApi).validateSmsTemplateEnabled(eq(reqVO.getSmsTemplateCode()));
        verifyNoInteractions(mailSendApi, notifyMessageSendApi);
        verify(alertConfigMapper).updateById(any(IotAlertConfigDO.class));
    }

    private static IotAlertConfigSaveReqVO randomSaveReqVO(Long id, Integer... receiveTypes) {
        return randomPojo(IotAlertConfigSaveReqVO.class, o -> {
            o.setId(id);
            o.setReceiveTypes(Arrays.asList(receiveTypes));
        });
    }

}

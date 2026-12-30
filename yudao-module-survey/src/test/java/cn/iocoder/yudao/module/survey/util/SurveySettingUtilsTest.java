package cn.iocoder.yudao.module.survey.util;

import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyIpLimitPeriodEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveySettingUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveySettingUtilsTest {

    @Test
    public void testGetChannelNameMap() {
        // 准备参数
        List<SurveyDO.Channel> channels = Collections.singletonList(buildChannel("wechat", "微信群"));

        // 调用
        Map<String, String> names = SurveySettingUtils.getChannelNameMap(channels);
        // 断言：包含系统保留的渠道
        assertEquals(3, names.size());
        assertEquals("默认渠道", names.get("default"));
        assertEquals("邮件", names.get("mail"));
        assertEquals("微信群", names.get("wechat"));

        // 调用，并断言：没有设置
        assertEquals(2, SurveySettingUtils.getChannelNameMap(null).size());
    }

    @Test
    public void testBuildPortableCollect() {
        // 准备参数
        SurveyDO.Collect collect = new SurveyDO.Collect().setPassword("123456").setCaptchaEnabled(true)
                .setIpLimitPeriod(SurveyIpLimitPeriodEnum.DAY.getPeriod()).setIpLimitCount(3)
                .setResultType(SurveyResultTypeEnum.REDIRECT.getType()).setRedirectUrl("https://www.iocoder.cn")
                .setClosedMessage("已结束").setResultMessage("<p>谢谢</p><script>alert(1)</script>");

        // 调用
        SurveyDO.Collect result = SurveySettingUtils.buildPortableCollect(collect);
        // 断言：去掉访问密码，文案清洗，其余保留；不修改入参
        assertNull(result.getPassword());
        assertTrue(result.getCaptchaEnabled());
        assertFalse(result.getOwnerMailEnabled());
        assertEquals(SurveyIpLimitPeriodEnum.DAY.getPeriod(), result.getIpLimitPeriod());
        assertEquals(3, result.getIpLimitCount());
        assertEquals(SurveyResultTypeEnum.REDIRECT.getType(), result.getResultType());
        assertEquals("https://www.iocoder.cn", result.getRedirectUrl());
        assertEquals("已结束", result.getClosedMessage());
        assertFalse(result.getResultMessage().contains("script"));
        assertEquals("123456", collect.getPassword());
    }

    @Test
    public void testBuildPortableCollect_invalid() {
        // 准备参数：不合法的取值
        SurveyDO.Collect collect = new SurveyDO.Collect().setIpLimitPeriod(99).setIpLimitCount(3)
                .setResultType(SurveyResultTypeEnum.REDIRECT.getType()).setRedirectUrl("javascript:alert(1)");

        // 调用
        SurveyDO.Collect result = SurveySettingUtils.buildPortableCollect(collect);
        // 断言：不合法的取值恢复默认
        assertNull(result.getIpLimitPeriod());
        assertNull(result.getIpLimitCount());
        assertNull(result.getRedirectUrl());
        assertEquals(SurveyResultTypeEnum.THANKS.getType(), result.getResultType());

        // 调用
        SurveyDO.Collect defaultCollect = SurveySettingUtils.buildPortableCollect(null);
        // 断言：没有设置时，开关为关闭而不是空
        assertEquals(SurveyResultTypeEnum.THANKS.getType(), defaultCollect.getResultType());
        assertFalse(defaultCollect.getCaptchaEnabled());
        assertFalse(defaultCollect.getOwnerMailEnabled());
        assertFalse(defaultCollect.getTempSaveEnabled());
        assertFalse(defaultCollect.getFillLastAnswer());
    }

    @Test
    public void testBuildPortableCollect_draft() {
        // 准备参数
        SurveyDO.Collect collect = new SurveyDO.Collect().setTempSaveEnabled(true).setFillLastAnswer(true);

        // 调用
        SurveyDO.Collect result = SurveySettingUtils.buildPortableCollect(collect);
        // 断言：新问卷为公开访问，不复制暂存与回填
        assertFalse(result.getTempSaveEnabled());
        assertFalse(result.getFillLastAnswer());
    }

    private static SurveyDO.Channel buildChannel(String code, String name) {
        return new SurveyDO.Channel().setCode(code).setName(name);
    }

}

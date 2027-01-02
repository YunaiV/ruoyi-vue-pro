package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyIpLimitPeriodEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.SETTING_INVALID;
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
                .setDeviceLimitPeriod(SurveyIpLimitPeriodEnum.QUARTER.getPeriod()).setDeviceLimitCount(1000)
                .setCaptchaAfterCount(2)
                .setResultType(SurveyResultTypeEnum.REDIRECT.getType()).setRedirectUrl("https://www.iocoder.cn")
                .setClosedMessage("已结束").setResultMessage("<p>谢谢</p><script>alert(1)</script>")
                .setSyncApiEnabled(true).setSyncApiKey("sync-key")
                .setReportShareEnabled(true).setReportSharePassword("report-pwd")
                .setWordPrintTemplateUrl("/print.docx").setWordPrintTemplateName("报名表.docx");

        // 调用
        SurveyDO.Collect result = SurveySettingUtils.buildPortableCollect(collect);
        // 断言：去掉访问密码、数据同步 API 密钥与公开统计报表，文案清洗，其余保留；不修改入参
        assertNull(result.getPassword());
        assertNull(result.getSyncApiEnabled());
        assertNull(result.getSyncApiKey());
        assertNull(result.getReportShareEnabled());
        assertNull(result.getReportSharePassword());
        assertTrue(result.getCaptchaEnabled());
        assertFalse(result.getOwnerMailEnabled());
        assertEquals(SurveyIpLimitPeriodEnum.DAY.getPeriod(), result.getIpLimitPeriod());
        assertEquals(3, result.getIpLimitCount());
        assertEquals(SurveyIpLimitPeriodEnum.QUARTER.getPeriod(), result.getDeviceLimitPeriod());
        assertEquals(1000, result.getDeviceLimitCount());
        assertEquals(2, result.getCaptchaAfterCount());
        assertEquals(SurveyResultTypeEnum.REDIRECT.getType(), result.getResultType());
        assertEquals("https://www.iocoder.cn", result.getRedirectUrl());
        assertEquals("已结束", result.getClosedMessage());
        assertFalse(result.getResultMessage().contains("script"));
        assertEquals("/print.docx", result.getWordPrintTemplateUrl());
        assertEquals("报名表.docx", result.getWordPrintTemplateName());
        assertEquals("123456", collect.getPassword());
        assertEquals("sync-key", collect.getSyncApiKey());
    }

    @Test
    public void testBuildPortableCollect_invalid() {
        // 准备参数：不合法的取值
        SurveyDO.Collect collect = new SurveyDO.Collect().setIpLimitPeriod(99).setIpLimitCount(3)
                .setDeviceLimitPeriod(SurveyIpLimitPeriodEnum.DAY.getPeriod()).setDeviceLimitCount(1001)
                .setCaptchaEnabled(false).setCaptchaAfterCount(1)
                .setResultType(SurveyResultTypeEnum.REDIRECT.getType()).setRedirectUrl("javascript:alert(1)");

        // 调用
        SurveyDO.Collect result = SurveySettingUtils.buildPortableCollect(collect);
        // 断言：不合法的取值恢复默认
        assertNull(result.getIpLimitPeriod());
        assertNull(result.getIpLimitCount());
        assertNull(result.getDeviceLimitPeriod());
        assertNull(result.getDeviceLimitCount());
        assertNull(result.getCaptchaAfterCount());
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
        assertFalse(defaultCollect.getSubmitConfirmEnabled());
        assertFalse(defaultCollect.getRedirectWithAnswerId());
    }

    @Test
    public void testBuildPortableCollect_wechat() {
        // 准备参数
        SurveyDO.Collect collect = new SurveyDO.Collect().setWechatAuthEnabled(true)
                .setWechatLimitPeriod(SurveyIpLimitPeriodEnum.DAY.getPeriod()).setWechatLimitCount(1)
                .setWechatShareTitle(StrUtil.repeat('题', 101)).setWechatShareDesc("描述")
                .setWechatShareImage("https://www.iocoder.cn/share.png");

        // 调用
        SurveyDO.Collect result = SurveySettingUtils.buildPortableCollect(collect);
        // 断言：标题截断，其余保留
        assertTrue(result.getWechatOnly());
        assertTrue(result.getWechatAuthEnabled());
        assertEquals(SurveyIpLimitPeriodEnum.DAY.getPeriod(), result.getWechatLimitPeriod());
        assertEquals(1, result.getWechatLimitCount());
        assertEquals(100, result.getWechatShareTitle().length());
        assertEquals("描述", result.getWechatShareDesc());
        assertEquals("https://www.iocoder.cn/share.png", result.getWechatShareImage());

        // 调用：不合法的取值
        result = SurveySettingUtils.buildPortableCollect(collect.setWechatLimitPeriod(99)
                .setWechatShareImage("javascript:alert(1)"));
        // 断言：恢复默认
        assertNull(result.getWechatLimitPeriod());
        assertNull(result.getWechatLimitCount());
        assertNull(result.getWechatShareImage());

        // 调用，并断言：没有设置时，开关为关闭而不是空
        result = SurveySettingUtils.buildPortableCollect(null);
        assertFalse(result.getWechatOnly());
        assertFalse(result.getWechatAuthEnabled());
    }

    @Test
    public void testBuildPortableCollect_result() {
        // 准备参数：感谢语超过关闭提示的长度上限
        String resultMessage = "<p>" + StrUtil.repeat('谢', 4000) + "</p>";
        SurveyDO.Collect collect = new SurveyDO.Collect().setSubmitConfirmEnabled(true)
                .setSubmitConfirmMessage(StrUtil.repeat('确', 201)).setResultMessage(resultMessage)
                .setResultImageUrl("/images/thanks.png").setRedirectUrl("https://www.iocoder.cn")
                .setRedirectWithAnswerId(true).setOwnerMailEnabled(true)
                .setNotifyEmails(Collections.singletonList("a@iocoder.cn"));

        // 调用
        SurveyDO.Collect result = SurveySettingUtils.buildPortableCollect(collect);
        // 断言：复制提交确认与结果页，提示语截断到上限
        assertTrue(result.getSubmitConfirmEnabled());
        assertEquals(StrUtil.repeat('确', 200), result.getSubmitConfirmMessage());
        assertEquals(resultMessage, result.getResultMessage());
        assertEquals("/images/thanks.png", result.getResultImageUrl());
        assertTrue(result.getRedirectWithAnswerId());
        // 断言：不复制额外通知邮箱
        assertTrue(result.getOwnerMailEnabled());
        assertNull(result.getNotifyEmails());

        // 准备参数：地址不合法
        collect.setResultImageUrl("javascript:alert(1)").setRedirectUrl("javascript:alert(1)");

        // 调用
        result = SurveySettingUtils.buildPortableCollect(collect);
        // 断言
        assertNull(result.getResultImageUrl());
        assertNull(result.getRedirectUrl());
        assertFalse(result.getRedirectWithAnswerId());
    }

    @Test
    public void testNormalizeNotifyEmails() {
        // 调用，并断言：去掉空格与空值，忽略大小写去重，保持顺序
        assertEquals(Arrays.asList("b@iocoder.cn", "a@iocoder.cn"), SurveySettingUtils.normalizeNotifyEmails(
                Arrays.asList(" B@iocoder.cn ", null, "", "a@iocoder.cn", "b@iocoder.cn")));

        // 调用，并断言：没有有效取值时为空
        assertNull(SurveySettingUtils.normalizeNotifyEmails(null));
        assertNull(SurveySettingUtils.normalizeNotifyEmails(Collections.singletonList("  ")));

        // 调用，并断言异常：格式不正确
        assertServiceException(() -> SurveySettingUtils.normalizeNotifyEmails(Arrays.asList("a@iocoder.cn", "abc")),
                SETTING_INVALID, "通知邮箱「abc」格式不正确");
    }

    @Test
    public void testIsCheckInEnabled() {
        // 准备参数
        SurveyDO survey = new SurveyDO().setAnonymous(false).setCollect(new SurveyDO.Collect());

        // 调用，并断言：匿名问卷始终不启用
        assertFalse(SurveySettingUtils.isCheckInEnabled(survey));
        survey.getCollect().setCheckInEnabled(true);
        assertTrue(SurveySettingUtils.isCheckInEnabled(survey));
        assertFalse(SurveySettingUtils.isCheckInEnabled(survey.setAnonymous(true)));
    }

    @Test
    public void testGetMaxSwitchScreenCount() {
        // 准备参数
        SurveyDO survey = new SurveyDO().setCollect(new SurveyDO.Collect().setMaxSwitchScreenCount(3));

        // 调用，并断言：没有开启切屏监测时不生效
        assertNull(SurveySettingUtils.getMaxSwitchScreenCount(survey));
        survey.getCollect().setSwitchScreenMonitorEnabled(true);
        assertEquals(3, SurveySettingUtils.getMaxSwitchScreenCount(survey));
    }

    @Test
    public void testIsRedirectWithAnswerId() {
        // 准备参数
        SurveyDO survey = new SurveyDO().setAnonymous(false);

        // 调用，并断言：没有收集设置
        assertFalse(SurveySettingUtils.isRedirectWithAnswerId(survey));

        // 调用，并断言：开启
        survey.setCollect(new SurveyDO.Collect().setRedirectWithAnswerId(true));
        assertTrue(SurveySettingUtils.isRedirectWithAnswerId(survey));

        // 调用，并断言：匿名问卷始终关闭
        assertFalse(SurveySettingUtils.isRedirectWithAnswerId(survey.setAnonymous(true)));
    }

    @Test
    public void testIsTempSaveEnabled() {
        // 准备参数
        SurveyDO.Collect collect = new SurveyDO.Collect().setTempSaveEnabled(true);
        SurveyDO survey = new SurveyDO().setAnonymous(false).setCollect(collect);

        // 调用，并断言：公开、密码访问无法识别填写人
        for (SurveyAccessModeEnum accessMode : Arrays.asList(SurveyAccessModeEnum.PUBLIC, SurveyAccessModeEnum.PASSWORD)) {
            collect.setWechatAuthEnabled(false);
            assertFalse(SurveySettingUtils.isTempSaveEnabled(survey.setAccessMode(accessMode.getMode())));
            // 调用，并断言：开启微信授权后可以识别，匿名问卷同样可以暂存
            collect.setWechatAuthEnabled(true);
            assertTrue(SurveySettingUtils.isTempSaveEnabled(survey.setAnonymous(false)));
            assertTrue(SurveySettingUtils.isTempSaveEnabled(survey.setAnonymous(true)));
        }

        // 调用，并断言：没有开启暂存
        collect.setTempSaveEnabled(false);
        assertFalse(SurveySettingUtils.isTempSaveEnabled(survey));
    }

    @Test
    public void testIsFillLastAnswer() {
        // 准备参数
        SurveyDO.Collect collect = new SurveyDO.Collect().setFillLastAnswer(true);
        SurveyDO survey = new SurveyDO().setAnonymous(false).setCollect(collect)
                .setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode());

        // 调用，并断言：开启微信授权后可以识别填写人
        assertFalse(SurveySettingUtils.isFillLastAnswer(survey));
        collect.setWechatAuthEnabled(true);
        assertTrue(SurveySettingUtils.isFillLastAnswer(survey));

        // 调用，并断言：匿名问卷始终关闭
        assertFalse(SurveySettingUtils.isFillLastAnswer(survey.setAnonymous(true)));
        assertFalse(SurveySettingUtils.isFillLastAnswer(survey.setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode())));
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

    @Test
    public void testBuildPortableCollect_period() {
        // 准备参数
        SurveyDO.Collect collect = new SurveyDO.Collect().setAnswerTimeLimit(30).setMinAnswerDuration(60)
                .setAllowedWeekdays(Arrays.asList(5, 1, 1)).setDailyStartTime("09:00").setDailyEndTime("18:00");

        // 调用
        SurveyDO.Collect result = SurveySettingUtils.buildPortableCollect(collect);
        // 断言
        assertEquals(30, result.getAnswerTimeLimit());
        assertEquals(60, result.getMinAnswerDuration());
        assertEquals(Arrays.asList(1, 5), result.getAllowedWeekdays());
        assertEquals("09:00", result.getDailyStartTime());
        assertEquals("18:00", result.getDailyEndTime());
    }

    @Test
    public void testBuildPortableCollect_periodInvalid() {
        // 准备参数：超出范围的取值
        SurveyDO.Collect collect = new SurveyDO.Collect().setAnswerTimeLimit(1441).setMinAnswerDuration(0)
                .setAllowedWeekdays(Arrays.asList(0, 8, null)).setDailyStartTime("18:00").setDailyEndTime("09:00");

        // 调用
        SurveyDO.Collect result = SurveySettingUtils.buildPortableCollect(collect);
        // 断言：均不限制
        assertNull(result.getAnswerTimeLimit());
        assertNull(result.getMinAnswerDuration());
        assertNull(result.getAllowedWeekdays());
        assertNull(result.getDailyStartTime());
        assertNull(result.getDailyEndTime());

        // 准备参数：时段只有一半，最短时长不小于限时
        collect = new SurveyDO.Collect().setAnswerTimeLimit(1).setMinAnswerDuration(60).setDailyStartTime("09:00");

        // 调用
        result = SurveySettingUtils.buildPortableCollect(collect);
        // 断言
        assertEquals(1, result.getAnswerTimeLimit());
        assertNull(result.getMinAnswerDuration());
        assertNull(result.getDailyStartTime());
    }

    @Test
    public void testIsInAllowedPeriod() {
        // 准备参数：2026-12-28 为周一
        LocalDateTime monday = LocalDateTime.of(2026, 12, 28, 0, 0);
        SurveyDO.Collect collect = new SurveyDO.Collect();

        // 调用，并断言：没有设置时始终可填
        assertTrue(SurveySettingUtils.isInAllowedPeriod(collect, monday));

        // 调用，并断言：星期
        collect.setAllowedWeekdays(Collections.singletonList(1));
        assertTrue(SurveySettingUtils.isInAllowedPeriod(collect, monday));
        assertFalse(SurveySettingUtils.isInAllowedPeriod(collect, monday.minusDays(1)));

        // 调用，并断言：每日时段；结束的那一分钟内仍可填写
        collect.setDailyStartTime("09:00").setDailyEndTime("23:59");
        assertFalse(SurveySettingUtils.isInAllowedPeriod(collect, monday.withHour(8).withMinute(59).withSecond(59)));
        assertTrue(SurveySettingUtils.isInAllowedPeriod(collect, monday.withHour(9)));
        assertTrue(SurveySettingUtils.isInAllowedPeriod(collect, monday.withHour(23).withMinute(59).withSecond(59)));
    }

    @Test
    public void testFormatAllowedPeriod() {
        // 调用，并断言：星期
        assertEquals("周一至周五", formatWeekdays(1, 2, 3, 4, 5));
        assertEquals("周六、周日", formatWeekdays(6, 7));
        assertEquals("周一至周三、周五", formatWeekdays(1, 2, 3, 5));
        assertEquals("每天", formatWeekdays(1, 2, 3, 4, 5, 6, 7));

        // 调用，并断言：每日时段
        assertEquals("每天 09:00-18:00", SurveySettingUtils.formatAllowedPeriod(new SurveyDO.Collect()
                .setDailyStartTime("09:00").setDailyEndTime("18:00")));
    }

    @Test
    public void testGetLimitBeginTime() {
        // 准备参数：2026-08-12 为周三，处于第三季度
        LocalDateTime now = LocalDateTime.of(2026, 8, 12, 10, 20, 30);

        // 调用，并断言
        assertLimitPeriod(SurveyIpLimitPeriodEnum.MINUTE, now, LocalDateTime.of(2026, 8, 12, 10, 20), Duration.ofMinutes(1));
        assertLimitPeriod(SurveyIpLimitPeriodEnum.HOUR, now, LocalDateTime.of(2026, 8, 12, 10, 0), Duration.ofHours(1));
        assertLimitPeriod(SurveyIpLimitPeriodEnum.DAY, now, LocalDateTime.of(2026, 8, 12, 0, 0), Duration.ofDays(1));
        assertLimitPeriod(SurveyIpLimitPeriodEnum.WEEK, now, LocalDateTime.of(2026, 8, 10, 0, 0), Duration.ofDays(7));
        assertLimitPeriod(SurveyIpLimitPeriodEnum.MONTH, now, LocalDateTime.of(2026, 8, 1, 0, 0), Duration.ofDays(31));
        assertLimitPeriod(SurveyIpLimitPeriodEnum.QUARTER, now, LocalDateTime.of(2026, 7, 1, 0, 0), Duration.ofDays(92));
        assertLimitPeriod(SurveyIpLimitPeriodEnum.YEAR, now, LocalDateTime.of(2026, 1, 1, 0, 0), Duration.ofDays(365));

        // 调用，并断言：不限周期
        assertNull(SurveySettingUtils.getLimitBeginTime(SurveyIpLimitPeriodEnum.TOTAL.getPeriod(), now));
        assertNull(SurveySettingUtils.getLimitTimeout(SurveyIpLimitPeriodEnum.TOTAL.getPeriod(), now));
    }

    @Test
    public void testGetLimitBeginTime_boundary() {
        // 调用，并断言：周一零点为本周的开始，周日仍属于本周，且可以跨年
        assertLimitPeriod(SurveyIpLimitPeriodEnum.WEEK, LocalDateTime.of(2026, 8, 10, 0, 0),
                LocalDateTime.of(2026, 8, 10, 0, 0), Duration.ofDays(7));
        assertLimitPeriod(SurveyIpLimitPeriodEnum.WEEK, LocalDateTime.of(2027, 1, 3, 23, 59, 59),
                LocalDateTime.of(2026, 12, 28, 0, 0), Duration.ofDays(7));

        // 调用，并断言：季度首月没有 31 日
        assertLimitPeriod(SurveyIpLimitPeriodEnum.QUARTER, LocalDateTime.of(2026, 5, 31, 12, 0),
                LocalDateTime.of(2026, 4, 1, 0, 0), Duration.ofDays(91));

        // 调用，并断言：闰年，以及一年的最后一刻
        assertLimitPeriod(SurveyIpLimitPeriodEnum.MONTH, LocalDateTime.of(2028, 2, 29, 12, 0),
                LocalDateTime.of(2028, 2, 1, 0, 0), Duration.ofDays(29));
        assertLimitPeriod(SurveyIpLimitPeriodEnum.YEAR, LocalDateTime.of(2028, 12, 31, 23, 59, 59),
                LocalDateTime.of(2028, 1, 1, 0, 0), Duration.ofDays(366));
    }

    @Test
    public void testMergeWordTemplate() {
        // 调用，并断言：没有传入时保留
        SurveyDO.Collect collect = mergeWordTemplate(null, null);
        assertEquals("/old.docx", collect.getWordPrintTemplateUrl());
        assertEquals("旧模板.docx", collect.getWordPrintTemplateName());

        // 调用，并断言：空串时移除
        collect = mergeWordTemplate("", "新模板.docx");
        assertNull(collect.getWordPrintTemplateUrl());
        assertNull(collect.getWordPrintTemplateName());

        // 调用，并断言：修改
        collect = mergeWordTemplate(" https://www.iocoder.cn/new.docx ", "新模板.docx");
        assertEquals("https://www.iocoder.cn/new.docx", collect.getWordPrintTemplateUrl());
        assertEquals("新模板.docx", collect.getWordPrintTemplateName());

        // 调用，并断言异常：其它协议
        for (String url : Arrays.asList("javascript:alert(1)", "file:///etc/passwd", "//evil.com/a.docx")) {
            assertServiceException(() -> mergeWordTemplate(url, "新模板.docx"),
                    SETTING_INVALID, "Word 套打模板地址须以 http://、https:// 或 / 开头");
        }
    }

    private static SurveyDO.Collect mergeWordTemplate(String url, String name) {
        SurveyDO.Collect collect = new SurveyDO.Collect().setWordPrintTemplateUrl(url).setWordPrintTemplateName(name);
        SurveySettingUtils.mergeWordTemplate(new SurveyDO.Collect().setWordPrintTemplateUrl("/old.docx")
                .setWordPrintTemplateName("旧模板.docx"), collect);
        return collect;
    }

    private static void assertLimitPeriod(SurveyIpLimitPeriodEnum period, LocalDateTime now,
                                          LocalDateTime beginTime, Duration timeout) {
        assertEquals(beginTime, SurveySettingUtils.getLimitBeginTime(period.getPeriod(), now));
        assertEquals(timeout, SurveySettingUtils.getLimitTimeout(period.getPeriod(), now));
    }

    private static String formatWeekdays(Integer... weekdays) {
        return SurveySettingUtils.formatAllowedPeriod(new SurveyDO.Collect().setAllowedWeekdays(Arrays.asList(weekdays)));
    }

    private static SurveyDO.Channel buildChannel(String code, String name) {
        return new SurveyDO.Channel().setCode(code).setName(name);
    }

}

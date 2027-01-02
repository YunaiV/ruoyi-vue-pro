package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.Week;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.ReUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.date.DateUtils;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateChannelsReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateCollectReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateShareQueriesReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateWebhooksReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyIpLimitPeriodEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyShareQueryFieldPermissionEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookMethodEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookPresetEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyFormatUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import lombok.experimental.UtilityClass;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;

/**
 * 问卷投放设置工具类
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveySettingUtils {

    /**
     * 默认链接占用的渠道码
     */
    public static final String CHANNEL_DEFAULT = "default";
    /**
     * 邮件邀请占用的渠道码
     */
    public static final String CHANNEL_MAIL = "mail";

    /**
     * 关闭提示的最大长度，超长时截断
     */
    private static final int CLOSED_MESSAGE_MAX_LENGTH = 2000;

    /**
     * 自动生成的 Webhook 签名密钥长度
     */
    private static final int SECRET_LENGTH = 32;
    /**
     * 查询码中随机串的长度
     */
    private static final int QUERY_CODE_RANDOM_LENGTH = 10;
    /**
     * 访问密码、查询密码的最小长度
     */
    private static final int PASSWORD_MIN_LENGTH = 4;

    /**
     * 获得收集设置，未设置过时返回空对象
     */
    public static SurveyDO.Collect getCollect(SurveyDO survey) {
        return survey.getCollect() != null ? survey.getCollect() : new SurveyDO.Collect();
    }

    /**
     * 是否能在换设备后识别同一填写人：内部员工、外部白名单，或开启了微信授权
     */
    private static boolean isRespondentIdentified(SurveyDO survey) {
        return SurveyAccessModeEnum.isIdentified(survey.getAccessMode()) || isWechatAuthEnabled(survey);
    }

    /**
     * 是否开启云端暂存续填；无法识别填写人时始终关闭。草稿不计入答卷，匿名问卷也可开启
     */
    public static boolean isTempSaveEnabled(SurveyDO survey) {
        return isRespondentIdentified(survey)
                && Boolean.TRUE.equals(getCollect(survey).getTempSaveEnabled());
    }

    /**
     * 是否开启自动回填上次提交的答卷；无法识别填写人，或匿名问卷始终关闭
     */
    public static boolean isFillLastAnswer(SurveyDO survey) {
        return isRespondentIdentified(survey)
                && !Boolean.TRUE.equals(survey.getAnonymous())
                && Boolean.TRUE.equals(getCollect(survey).getFillLastAnswer());
    }

    /**
     * 跳转时是否携带答卷编号；匿名问卷始终关闭，避免外部站点通过编号关联到填写人
     */
    public static boolean isRedirectWithAnswerId(SurveyDO survey) {
        return !Boolean.TRUE.equals(survey.getAnonymous())
                && Boolean.TRUE.equals(getCollect(survey).getRedirectWithAnswerId());
    }

    /**
     * 整理额外通知邮箱：去掉首尾空格与空值，统一为小写后去重，并校验格式
     *
     * @param emails 邮箱，可为空
     * @return 整理后的邮箱；没有时返回 null，表示只通知负责人
     */
    public static List<String> normalizeNotifyEmails(List<String> emails) {
        Set<String> result = convertLinkedSet(emails, email -> email.trim().toLowerCase(), StrUtil::isNotBlank);
        for (String email : result) {
            if (!SurveyFormatUtils.isEmail(email)) {
                throw exception(SETTING_INVALID, "通知邮箱「" + email + "」格式不正确");
            }
        }
        return result.isEmpty() ? null : new ArrayList<>(result);
    }

    /**
     * 当前是否在可填写的星期与每日时段内；没有设置时始终可填
     *
     * @param collect 收集设置
     * @param now 当前时间；按分钟比较，每日开始、结束的那一分钟均可填写
     * @return 是否可填写
     */
    public static boolean isInAllowedPeriod(SurveyDO.Collect collect, LocalDateTime now) {
        // 1. 星期
        if (CollUtil.isNotEmpty(collect.getAllowedWeekdays())
                && !collect.getAllowedWeekdays().contains(now.getDayOfWeek().getValue())) {
            return false;
        }
        // 2. 每日时段
        if (collect.getDailyStartTime() == null || collect.getDailyEndTime() == null) {
            return true;
        }
        LocalDate today = now.toLocalDate();
        return LocalDateTimeUtils.isBetween(today.atTime(LocalTime.parse(collect.getDailyStartTime())),
                today.atTime(LocalTime.parse(collect.getDailyEndTime())), now.truncatedTo(ChronoUnit.MINUTES));
    }

    /**
     * 格式化可填写的星期与每日时段，如「周一至周五 09:00-18:00」「每天 09:00-18:00」「周六、周日」
     */
    public static String formatAllowedPeriod(SurveyDO.Collect collect) {
        String weekdays = formatWeekdays(normalizeWeekdays(collect.getAllowedWeekdays()));
        return collect.getDailyStartTime() == null || collect.getDailyEndTime() == null ? weekdays
                : weekdays + " " + collect.getDailyStartTime() + "-" + collect.getDailyEndTime();
    }

    /**
     * 格式化星期；连续 3 天及以上合并为「周一至周三」
     */
    private static String formatWeekdays(List<Integer> weekdays) {
        if (CollUtil.isEmpty(weekdays) || weekdays.size() == DayOfWeek.values().length) {
            return "每天";
        }
        List<String> names = new ArrayList<>();
        int beginIndex = 0;
        while (beginIndex < weekdays.size()) {
            // 1. 找到从 beginIndex 起连续的最后一天
            int endIndex = beginIndex;
            while (endIndex + 1 < weekdays.size() && weekdays.get(endIndex + 1) == weekdays.get(endIndex) + 1) {
                endIndex++;
            }
            // 2. 拼接名称
            if (endIndex - beginIndex >= 2) {
                names.add(getWeekdayName(weekdays.get(beginIndex)) + "至" + getWeekdayName(weekdays.get(endIndex)));
            } else {
                names.addAll(convertList(weekdays.subList(beginIndex, endIndex + 1), SurveySettingUtils::getWeekdayName));
            }
            beginIndex = endIndex + 1;
        }
        return StrUtil.join("、", names);
    }

    private static String getWeekdayName(Integer weekday) {
        return Week.of(DayOfWeek.of(weekday)).toChinese("周");
    }

    /**
     * 整理星期：去重后升序排列，忽略 1 至 7 以外的取值
     *
     * @param weekdays 星期，可为空
     * @return 整理后的星期；没有有效取值时返回 null，表示每天
     */
    public static List<Integer> normalizeWeekdays(List<Integer> weekdays) {
        List<Integer> result = new ArrayList<>(new TreeSet<>(filterList(weekdays,
                weekday -> isInRange(weekday, DayOfWeek.values().length))));
        return result.isEmpty() ? null : result;
    }

    /**
     * 是否为 1 至 max 之间的整数
     */
    private static boolean isInRange(Integer value, int max) {
        return value != null && value >= 1 && value <= max;
    }

    /**
     * 获得 IP、设备、微信号限次当前周期的开始时间；每周从周一开始
     *
     * @param period 限次周期，枚举 {@link SurveyIpLimitPeriodEnum}
     * @param now 当前时间
     * @return 开始时间；不限周期时返回 null
     */
    public static LocalDateTime getLimitBeginTime(Integer period, LocalDateTime now) {
        SurveyIpLimitPeriodEnum periodEnum = SurveyIpLimitPeriodEnum.of(period);
        if (periodEnum == null) {
            return null;
        }
        LocalDateTime today = now.truncatedTo(ChronoUnit.DAYS);
        switch (periodEnum) {
            case MINUTE:
                return now.truncatedTo(ChronoUnit.MINUTES);
            case HOUR:
                return now.truncatedTo(ChronoUnit.HOURS);
            case DAY:
                return today;
            case WEEK:
                return today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH:
                return today.withDayOfMonth(1);
            case QUARTER:
                return today.withDayOfMonth(1).withMonth(now.getMonth().firstMonthOfQuarter().getValue());
            case YEAR:
                return today.withDayOfYear(1);
            default:
                return null;
        }
    }

    /**
     * 获得 IP、设备、微信号限次当前周期的完整时长；计数键带有周期的开始时间，用它作为过期时间即可覆盖整个周期
     *
     * @param period 限次周期，枚举 {@link SurveyIpLimitPeriodEnum}
     * @param now 当前时间
     * @return 时长；不限周期时返回 null
     */
    public static Duration getLimitTimeout(Integer period, LocalDateTime now) {
        LocalDateTime beginTime = getLimitBeginTime(period, now);
        return beginTime == null ? null
                : Duration.between(beginTime, beginTime.plus(SurveyIpLimitPeriodEnum.of(period).getAmount()));
    }

    /**
     * 是否开启单 IP 限填
     */
    public static boolean isIpLimitEnabled(SurveyDO.Collect collect) {
        return collect.getIpLimitPeriod() != null && collect.getIpLimitCount() != null;
    }

    /**
     * 是否开启单设备限填
     */
    public static boolean isDeviceLimitEnabled(SurveyDO.Collect collect) {
        return collect.getDeviceLimitPeriod() != null && collect.getDeviceLimitCount() != null;
    }

    /**
     * 是否仅允许在微信内填写；开启微信授权时同样只能在微信内填写，内部问卷始终关闭
     */
    public static boolean isWechatOnly(SurveyDO survey) {
        return ObjUtil.notEqual(survey.getAccessMode(), SurveyAccessModeEnum.PRIVATE.getMode())
                && (Boolean.TRUE.equals(getCollect(survey).getWechatOnly()) || isWechatAuthEnabled(survey));
    }

    /**
     * 是否开启微信授权填报；内部问卷按员工账号识别，始终关闭
     */
    public static boolean isWechatAuthEnabled(SurveyDO survey) {
        return ObjUtil.notEqual(survey.getAccessMode(), SurveyAccessModeEnum.PRIVATE.getMode())
                && Boolean.TRUE.equals(getCollect(survey).getWechatAuthEnabled());
    }

    /**
     * 是否开启单微信号限填；没有开启微信授权时无法识别微信号，始终关闭
     */
    public static boolean isWechatLimitEnabled(SurveyDO survey) {
        SurveyDO.Collect collect = getCollect(survey);
        return isWechatAuthEnabled(survey) && collect.getWechatLimitPeriod() != null && collect.getWechatLimitCount() != null;
    }

    /**
     * 是否开启答卷审核
     */
    public static boolean isAuditEnabled(SurveyDO survey) {
        return Boolean.TRUE.equals(getCollect(survey).getAuditEnabled());
    }

    /**
     * 是否开启签到核销；核销会关联到填写人，匿名问卷始终关闭
     */
    public static boolean isCheckInEnabled(SurveyDO survey) {
        return !Boolean.TRUE.equals(survey.getAnonymous())
                && Boolean.TRUE.equals(getCollect(survey).getCheckInEnabled());
    }

    /**
     * 是否开启切屏监测
     */
    public static boolean isSwitchScreenMonitorEnabled(SurveyDO survey) {
        return Boolean.TRUE.equals(getCollect(survey).getSwitchScreenMonitorEnabled());
    }

    /**
     * 获得允许切屏的次数
     *
     * @param survey 问卷
     * @return 次数；没有开启切屏监测，或没有设置上限时返回 null
     */
    public static Integer getMaxSwitchScreenCount(SurveyDO survey) {
        return isSwitchScreenMonitorEnabled(survey) ? getCollect(survey).getMaxSwitchScreenCount() : null;
    }

    /**
     * 整理微信投放与分享设置：开启微信授权时同时开启仅微信内填写，不适用的设置清空
     *
     * @param collect 收集设置，会被修改
     * @param internal 是否为内部问卷；内部问卷不支持微信投放与分享
     */
    public static void normalizeWechat(SurveyDO.Collect collect, boolean internal) {
        boolean authEnabled = !internal && Boolean.TRUE.equals(collect.getWechatAuthEnabled());
        collect.setWechatAuthEnabled(authEnabled)
                .setWechatOnly(authEnabled || (!internal && Boolean.TRUE.equals(collect.getWechatOnly())))
                .setWechatShareTitle(internal ? null : StrUtil.trimToNull(collect.getWechatShareTitle()))
                .setWechatShareDesc(internal ? null : StrUtil.trimToNull(collect.getWechatShareDesc()))
                .setWechatShareImage(internal ? null : StrUtil.trimToNull(collect.getWechatShareImage()));
        if (!authEnabled || collect.getWechatLimitCount() == null) {
            collect.setWechatLimitPeriod(null).setWechatLimitCount(null);
        }
    }

    /**
     * 校验微信分享图标的地址，为空时使用默认图标
     *
     * @param collect 收集设置
     */
    public static void validateWechatShare(SurveyDO.Collect collect) {
        if (StrUtil.isNotEmpty(collect.getWechatShareImage()) && !SurveyUrlUtils.isSafeUrl(collect.getWechatShareImage())) {
            throw exception(SETTING_INVALID, "微信分享图标地址须以 http://、https:// 或 / 开头");
        }
    }

    /**
     * 合并 Word 套打模板：没有传入地址时保留原模板，传入空串时移除
     *
     * @param oldCollect 原收集设置
     * @param collect 新的收集设置，会被修改
     */
    public static void mergeWordTemplate(SurveyDO.Collect oldCollect, SurveyDO.Collect collect) {
        // 情况一：不修改；保存其它收集设置时不传，避免覆盖同时上传的模板
        if (collect.getWordPrintTemplateUrl() == null) {
            collect.setWordPrintTemplateUrl(oldCollect.getWordPrintTemplateUrl())
                    .setWordPrintTemplateName(oldCollect.getWordPrintTemplateName());
            return;
        }
        // 情况二：移除
        String url = StrUtil.trimToNull(collect.getWordPrintTemplateUrl());
        if (url == null) {
            collect.setWordPrintTemplateUrl(null).setWordPrintTemplateName(null);
            return;
        }
        // 情况三：修改
        if (!SurveyUrlUtils.isSafeUrl(url)) {
            throw exception(SETTING_INVALID, "Word 套打模板地址须以 http://、https:// 或 / 开头");
        }
        collect.setWordPrintTemplateUrl(url)
                .setWordPrintTemplateName(StrUtil.trimToNull(collect.getWordPrintTemplateName()));
    }

    /**
     * 是否为系统保留的渠道码
     */
    public static boolean isReservedChannel(String code) {
        return CHANNEL_DEFAULT.equals(code) || CHANNEL_MAIL.equals(code);
    }

    /**
     * 获得渠道名
     *
     * @param channels 渠道列表，可为空
     * @return 渠道名 Map，Key 为渠道码；包含系统保留的默认渠道与邮件渠道
     */
    public static Map<String, String> getChannelNameMap(List<SurveyDO.Channel> channels) {
        Map<String, String> names = new HashMap<>();
        names.put(CHANNEL_DEFAULT, "默认渠道");
        names.put(CHANNEL_MAIL, "邮件");
        CollUtil.emptyIfNull(channels).forEach(channel -> names.put(channel.getCode(), channel.getName()));
        return names;
    }

    /**
     * 渠道是否启用；没有设置过时视为启用
     */
    private static boolean isChannelEnabled(Boolean enabled) {
        return enabled == null || enabled;
    }

    /**
     * 校验投放渠道没有停用；没有配置过的渠道码不拦截
     *
     * @param survey 问卷
     * @param channelCode 渠道码，可为空
     */
    public static void validateChannelEnabled(SurveyDO survey, String channelCode) {
        if (anyMatch(CollUtil.emptyIfNull(survey.getChannels()),
                channel -> channel.getCode().equals(channelCode) && !isChannelEnabled(channel.getEnabled()))) {
            throw exception(SHARE_CHANNEL_DISABLED);
        }
    }

    /**
     * 构建投放渠道；没有传入启用状态时默认启用
     *
     * @param channels 更新信息
     * @return 投放渠道列表
     */
    public static List<SurveyDO.Channel> buildChannels(List<SurveySettingUpdateChannelsReqVO.Channel> channels) {
        return convertList(channels, channel -> BeanUtils.toBean(channel, SurveyDO.Channel.class)
                .setEnabled(isChannelEnabled(channel.getEnabled())));
    }

    /**
     * 构建可迁移到其他问卷的收集设置：去掉访问密码、额外通知邮箱、数据同步 API 密钥与公开统计报表，不合法的取值恢复默认
     *
     * @param collect 收集设置，可为空；不会被修改
     * @return 新的收集设置
     */
    public static SurveyDO.Collect buildPortableCollect(SurveyDO.Collect collect) {
        // 1. 没有收集设置时，使用默认值：关闭所有开关，提交后展示感谢页；新问卷为公开访问，暂存与回填不复制
        SurveyDO.Collect result = new SurveyDO.Collect().setCaptchaEnabled(false).setOwnerMailEnabled(false)
                .setTempSaveEnabled(false).setFillLastAnswer(false)
                .setSubmitConfirmEnabled(false).setRedirectWithAnswerId(false)
                .setWechatOnly(false).setWechatAuthEnabled(false)
                .setSwitchScreenMonitorEnabled(false).setAuditEnabled(false).setCheckInEnabled(false)
                .setResultType(SurveyResultTypeEnum.THANKS.getType());
        if (collect == null) {
            return result;
        }

        // 2.1 复制开关与文案；访问密码、数据同步 API 与公开统计报表的开关和密钥不复制，文案重新清洗
        // 额外通知邮箱也不复制，避免新问卷的答卷通知发给原问卷的收件人
        result.setCaptchaEnabled(Boolean.TRUE.equals(collect.getCaptchaEnabled()))
                .setOwnerMailEnabled(Boolean.TRUE.equals(collect.getOwnerMailEnabled()))
                .setSubmitConfirmEnabled(Boolean.TRUE.equals(collect.getSubmitConfirmEnabled()))
                .setSubmitConfirmMessage(StrUtil.subPre(StrUtil.trimToNull(collect.getSubmitConfirmMessage()),
                        SurveyDO.SUBMIT_CONFIRM_MESSAGE_MAX_LENGTH))
                .setClosedMessage(cleanMessage(collect.getClosedMessage(), CLOSED_MESSAGE_MAX_LENGTH))
                .setResultMessage(cleanMessage(collect.getResultMessage(), SurveyDO.RESULT_MESSAGE_MAX_LENGTH));
        // 2.2 复制结果页配图；只接受 http(s) 地址或站内路径
        if (SurveyContentUtils.isValidUrl(collect.getResultImageUrl())) {
            result.setResultImageUrl(StrUtil.emptyToNull(collect.getResultImageUrl()));
        }

        // 3.1 复制单 IP 限填；周期与次数都合法时才生效
        if (ArrayUtil.contains(SurveyIpLimitPeriodEnum.ARRAYS, collect.getIpLimitPeriod())
                && collect.getIpLimitCount() != null && collect.getIpLimitCount() > 0) {
            result.setIpLimitPeriod(collect.getIpLimitPeriod()).setIpLimitCount(collect.getIpLimitCount());
        }
        // 3.2 复制单设备限填；规则同上
        if (ArrayUtil.contains(SurveyIpLimitPeriodEnum.ARRAYS, collect.getDeviceLimitPeriod())
                && isInRange(collect.getDeviceLimitCount(), SurveyDO.DEVICE_LIMIT_COUNT_MAX)) {
            result.setDeviceLimitPeriod(collect.getDeviceLimitPeriod()).setDeviceLimitCount(collect.getDeviceLimitCount());
        }
        // 3.3 复制滑块验证的触发次数；没有开启滑块验证时不生效
        if (Boolean.TRUE.equals(result.getCaptchaEnabled())
                && isInRange(collect.getCaptchaAfterCount(), SurveyDO.CAPTCHA_AFTER_COUNT_MAX)) {
            result.setCaptchaAfterCount(collect.getCaptchaAfterCount());
        }

        // 3.4 复制微信投放与分享；规则同上，分享图标只接受 http(s) 地址或站内路径
        result.setWechatOnly(collect.getWechatOnly()).setWechatAuthEnabled(collect.getWechatAuthEnabled())
                .setWechatShareTitle(StrUtil.subPre(collect.getWechatShareTitle(), SurveyDO.WECHAT_SHARE_TITLE_MAX_LENGTH))
                .setWechatShareDesc(StrUtil.subPre(collect.getWechatShareDesc(), SurveyDO.WECHAT_SHARE_DESC_MAX_LENGTH));
        if (SurveyUrlUtils.isSafeUrl(collect.getWechatShareImage())) {
            result.setWechatShareImage(collect.getWechatShareImage());
        }
        if (ArrayUtil.contains(SurveyIpLimitPeriodEnum.ARRAYS, collect.getWechatLimitPeriod())
                && isInRange(collect.getWechatLimitCount(), SurveyDO.WECHAT_LIMIT_COUNT_MAX)) {
            result.setWechatLimitPeriod(collect.getWechatLimitPeriod()).setWechatLimitCount(collect.getWechatLimitCount());
        }
        normalizeWechat(result, false);

        // 4.1 复制跳转地址，以及是否携带答卷编号；只接受 http(s) 地址
        boolean redirectValid = HttpUtils.isHttpUrl(collect.getRedirectUrl());
        if (redirectValid) {
            result.setRedirectUrl(collect.getRedirectUrl())
                    .setRedirectWithAnswerId(Boolean.TRUE.equals(collect.getRedirectWithAnswerId()));
        }
        // 4.2 复制结果页类型；选择跳转但地址不合法时，保持默认的感谢页
        if (ArrayUtil.contains(SurveyResultTypeEnum.ARRAYS, collect.getResultType())
                && (redirectValid || ObjUtil.notEqual(collect.getResultType(), SurveyResultTypeEnum.REDIRECT.getType()))) {
            result.setResultType(collect.getResultType());
        }

        // 5.1 复制可填写的星期与每日时段；时段不合法时不限制
        result.setAllowedWeekdays(normalizeWeekdays(collect.getAllowedWeekdays()));
        if (isDailyTimeValid(collect.getDailyStartTime(), collect.getDailyEndTime())) {
            result.setDailyStartTime(collect.getDailyStartTime()).setDailyEndTime(collect.getDailyEndTime());
        }
        // 5.2 复制答题限时与最短答题时长；最短时长不小于限时时，只保留限时
        if (isInRange(collect.getAnswerTimeLimit(), SurveyDO.ANSWER_TIME_LIMIT_MAX)) {
            result.setAnswerTimeLimit(collect.getAnswerTimeLimit());
        }
        if (isInRange(collect.getMinAnswerDuration(), SurveyDO.MIN_ANSWER_DURATION_MAX)
                && (result.getAnswerTimeLimit() == null
                || collect.getMinAnswerDuration() < result.getAnswerTimeLimit() * 60)) {
            result.setMinAnswerDuration(collect.getMinAnswerDuration());
        }
        // 5.3 复制答卷审核、签到核销与切屏监测；没有开启切屏监测时，不复制允许切屏的次数
        result.setAuditEnabled(Boolean.TRUE.equals(collect.getAuditEnabled()))
                .setCheckInEnabled(Boolean.TRUE.equals(collect.getCheckInEnabled()))
                .setSwitchScreenMonitorEnabled(Boolean.TRUE.equals(collect.getSwitchScreenMonitorEnabled()));
        if (result.getSwitchScreenMonitorEnabled()
                && isInRange(collect.getMaxSwitchScreenCount(), SurveyDO.SWITCH_SCREEN_COUNT_MAX)) {
            result.setMaxSwitchScreenCount(collect.getMaxSwitchScreenCount());
        }
        // 5.4 复制 Word 套打模板；题目 Key 不变，占位符仍然有效
        if (SurveyUrlUtils.isSafeUrl(collect.getWordPrintTemplateUrl())) {
            result.setWordPrintTemplateUrl(collect.getWordPrintTemplateUrl()).setWordPrintTemplateName(StrUtil.subPre(
                    collect.getWordPrintTemplateName(), SurveyDO.WORD_PRINT_TEMPLATE_NAME_MAX_LENGTH));
        }
        return result;
    }

    /**
     * 每日可填时段是否合法：格式均为 HH:mm，且开始时间早于结束时间
     */
    private static boolean isDailyTimeValid(String startTime, String endTime) {
        return ReUtil.isMatch(DateUtils.REGEX_HOUR_MINUTE, startTime)
                && ReUtil.isMatch(DateUtils.REGEX_HOUR_MINUTE, endTime)
                && startTime.compareTo(endTime) < 0;
    }

    /**
     * 截断并清洗提示文案
     */
    private static String cleanMessage(String message, int maxLength) {
        return SurveyContentUtils.cleanHtml(StrUtil.maxLength(message, maxLength));
    }

    /**
     * 构建投放设置；访问密码与查询密码只返回是否已设置
     *
     * @param survey 问卷
     * @param permissionLevel 用户的权限级别
     * @return 投放设置；只读权限时不返回 Webhook、公开查询、数据同步 API 与公开统计报表
     */
    public static SurveySettingRespVO buildSetting(SurveyDO survey, Integer permissionLevel) {
        // 1. 收集设置与投放渠道
        SurveyDO.Collect collect = SurveySettingUtils.getCollect(survey);
        SurveySettingRespVO respVO = new SurveySettingRespVO().setSurveyId(survey.getId())
                .setAccessMode(survey.getAccessMode()).setRespondentScope(survey.getRespondentScope())
                .setPerRespondentLimit(survey.getPerRespondentLimit()).setStartTime(survey.getStartTime())
                .setEndTime(survey.getEndTime()).setMaxAnswerCount(survey.getMaxAnswerCount())
                .setAnonymous(survey.getAnonymous())
                .setCollect(BeanUtils.toBean(collect, SurveySettingRespVO.Collect.class)
                        .setHasPassword(StrUtil.isNotEmpty(collect.getPassword()))
                        .setSubmitConfirmEnabled(Boolean.TRUE.equals(collect.getSubmitConfirmEnabled()))
                        .setRedirectWithAnswerId(isRedirectWithAnswerId(survey))
                        .setWechatOnly(isWechatOnly(survey)).setWechatAuthEnabled(isWechatAuthEnabled(survey))
                        .setTempSaveEnabled(isTempSaveEnabled(survey)).setFillLastAnswer(isFillLastAnswer(survey))
                        .setSwitchScreenMonitorEnabled(isSwitchScreenMonitorEnabled(survey))
                        .setMaxSwitchScreenCount(getMaxSwitchScreenCount(survey))
                        .setAuditEnabled(isAuditEnabled(survey)).setCheckInEnabled(isCheckInEnabled(survey)))
                .setChannels(convertList(survey.getChannels(),
                        channel -> BeanUtils.toBean(channel, SurveySettingRespVO.Channel.class)
                                .setEnabled(isChannelEnabled(channel.getEnabled()))))
                .setEvaluation(survey.getContent().getEvaluation())
                .setPermissionLevel(permissionLevel);
        // 2. Webhook、公开查询、数据同步 API 与公开统计报表会把数据提供给外部，只读时不返回
        if (!SurveyPermissionLevelEnum.canWrite(permissionLevel)) {
            return respVO;
        }
        return respVO.setWebhooks(convertList(survey.getWebhooks(),
                        webhook -> BeanUtils.toBean(webhook, SurveySettingRespVO.Webhook.class)
                                .setMethod(SurveyWebhookMethodEnum.normalize(webhook.getPreset(), webhook.getMethod()))))
                .setShareQueries(convertList(survey.getShareQueries(),
                        shareQuery -> BeanUtils.toBean(shareQuery, SurveySettingRespVO.ShareQuery.class)
                                .setHasPassword(StrUtil.isNotEmpty(shareQuery.getPassword()))))
                .setSyncApi(new SurveySettingRespVO.SyncApi().setEnabled(Boolean.TRUE.equals(collect.getSyncApiEnabled()))
                        .setApiKey(collect.getSyncApiKey()))
                .setReportShare(new SurveySettingRespVO.ReportShare()
                        .setEnabled(Boolean.TRUE.equals(collect.getReportShareEnabled()))
                        .setPassword(collect.getReportSharePassword()));
    }

    /**
     * 校验访问模式所需的密码与填写范围，以及匿名问卷不支持的设置
     *
     * @param survey 问卷
     * @param updateReqVO 更新信息
     * @param collect 合并后的收集设置
     */
    public static void validateAccess(SurveyDO survey, SurveySettingUpdateCollectReqVO updateReqVO,
                                      SurveyDO.Collect collect) {
        Integer accessMode = updateReqVO.getAccessMode();
        if (SurveyAccessModeEnum.PASSWORD.getMode().equals(accessMode) && StrUtil.isEmpty(collect.getPassword())) {
            throw exception(SETTING_PASSWORD_REQUIRED);
        }
        if (SurveyAccessModeEnum.PRIVATE.getMode().equals(accessMode) && updateReqVO.getRespondentScope() == null) {
            throw exception(SETTING_INVALID, "请选择内部员工的填写范围");
        }
        if (Boolean.TRUE.equals(survey.getAnonymous()) && Boolean.TRUE.equals(collect.getCheckInEnabled())) {
            throw exception(SETTING_ANONYMOUS_NOT_ALLOWED, "签到核销");
        }
    }

    /**
     * 校验提交后的展示内容
     *
     * @param survey 问卷
     * @param collect 合并后的收集设置
     */
    public static void validateResult(SurveyDO survey, SurveyDO.Collect collect) {
        if (SurveyResultTypeEnum.VOTE.getType().equals(collect.getResultType())
                && Boolean.TRUE.equals(survey.getAnonymous())) {
            throw exception(SETTING_ANONYMOUS_NOT_ALLOWED, "公开投票结果");
        }
        if (SurveyResultTypeEnum.REDIRECT.getType().equals(collect.getResultType())
                && !HttpUtils.isHttpUrl(collect.getRedirectUrl())) {
            throw exception(SETTING_INVALID, "跳转地址须以 http:// 或 https:// 开头");
        }
        if (!SurveyContentUtils.isValidUrl(collect.getResultImageUrl())) {
            throw exception(SETTING_INVALID, "结果页配图地址须以 http://、https:// 或 / 开头");
        }
    }

    /**
     * 校验回收上限不小于已回收数量
     *
     * @param survey 问卷
     * @param maxAnswerCount 回收上限，0 表示不限
     */
    public static void validateMaxAnswerCount(SurveyDO survey, Integer maxAnswerCount) {
        if (maxAnswerCount > 0 && maxAnswerCount < survey.getAnswerCount()) {
            throw exception(SETTING_MAX_ANSWER_COUNT_TOO_SMALL, survey.getAnswerCount());
        }
    }

    /**
     * 校验渠道码不重复，且不使用系统保留值
     *
     * @param channels 渠道列表
     */
    public static void validateChannels(List<SurveySettingUpdateChannelsReqVO.Channel> channels) {
        Set<String> codes = new HashSet<>();
        for (SurveySettingUpdateChannelsReqVO.Channel channel : channels) {
            if (SurveySettingUtils.isReservedChannel(channel.getCode())) {
                throw exception(SETTING_INVALID, "渠道码「" + channel.getCode() + "」为系统保留");
            }
            if (!codes.add(channel.getCode())) {
                throw exception(SETTING_INVALID, "渠道码「" + channel.getCode() + "」重复");
            }
        }
    }

    /**
     * 构建 Webhook 订阅
     *
     * @param oldWebhook 原订阅，新增时为空
     * @param item 更新信息
     * @param allowPrivate 推送地址是否允许为私网地址
     * @return Webhook 订阅
     */
    public static SurveyDO.Webhook buildWebhook(SurveyDO.Webhook oldWebhook, SurveySettingUpdateWebhooksReqVO.Webhook item,
                                                boolean allowPrivate) {
        SurveyWebhookUtils.validateUrl(item.getUrl(), allowPrivate);
        return new SurveyDO.Webhook()
                .setId(oldWebhook != null ? oldWebhook.getId() : IdUtil.fastSimpleUUID())
                .setName(item.getName()).setPreset(item.getPreset()).setEnabled(item.getEnabled())
                .setEvents(CollUtil.distinct(item.getEvents()))
                .setMethod(SurveyWebhookMethodEnum.normalize(item.getPreset(), item.getMethod()))
                .setUrl(item.getUrl()).setSecret(buildWebhookSecret(oldWebhook, item));
    }

    /**
     * 构建签名密钥：群机器人的密钥由平台提供，按传入值保存；通用 JSON 必须签名，没有密钥或要求重置时自动生成
     */
    private static String buildWebhookSecret(SurveyDO.Webhook oldWebhook, SurveySettingUpdateWebhooksReqVO.Webhook item) {
        // 情况一：群机器人，为空表示不加签
        if (ObjUtil.notEqual(item.getPreset(), SurveyWebhookPresetEnum.GENERIC.getPreset())) {
            return StrUtil.emptyToNull(item.getSecret());
        }
        // 情况二：通用 JSON。已有密钥只能通过重置更换，避免他人重置后，被页面上的旧密钥覆盖
        if (Boolean.TRUE.equals(item.getResetSecret())) {
            return RandomUtil.randomString(SECRET_LENGTH);
        }
        // 切换预设后，原密钥属于另一个平台，不再沿用
        if (oldWebhook != null && ObjUtil.equal(oldWebhook.getPreset(), item.getPreset())
                && StrUtil.isNotEmpty(oldWebhook.getSecret())) {
            return oldWebhook.getSecret();
        }
        return StrUtil.isNotEmpty(item.getSecret()) ? item.getSecret() : RandomUtil.randomString(SECRET_LENGTH);
    }

    /**
     * 匿名问卷只能停用或移除已有的公开查询；其余配置沿用原值，避免处理其中一条时被其他条拦截
     *
     * @param oldQuery 原公开查询，新增时为空
     * @param item 更新信息
     * @return 公开查询
     */
    public static SurveyDO.ShareQuery buildAnonymousShareQuery(SurveyDO.ShareQuery oldQuery,
                                                               SurveySettingUpdateShareQueriesReqVO.ShareQuery item) {
        boolean enabled = Boolean.TRUE.equals(item.getEnabled());
        if (oldQuery == null || (enabled && !Boolean.TRUE.equals(oldQuery.getEnabled()))) {
            throw exception(SETTING_ANONYMOUS_NOT_ALLOWED, "公开查询");
        }
        return oldQuery.setEnabled(enabled);
    }

    /**
     * 构建公开查询，并校验条件题与字段权限
     *
     * @param survey 问卷
     * @param questionMap 可引用的题目，Key 为题目 Key
     * @param oldQuery 原公开查询，新增时为空
     * @param item 更新信息
     * @return 公开查询
     */
    public static SurveyDO.ShareQuery buildShareQuery(SurveyDO survey, Map<String, SurveyQuestion> questionMap,
                                                      SurveyDO.ShareQuery oldQuery,
                                                      SurveySettingUpdateShareQueriesReqVO.ShareQuery item) {
        // 1. 仅停用或原样保留时沿用原值，避免无效的旧配置无法停用，或拦截其它公开查询的保存
        if (isRetained(oldQuery, item)) {
            // 已删除的题目不再保留
            oldQuery.getFields().keySet().retainAll(questionMap.keySet());
            if (Boolean.TRUE.equals(item.getEnabled())) {
                validateAllowUpdate(oldQuery);
            }
            return oldQuery.setEnabled(item.getEnabled());
        }

        // 2.1 条件题；停用时允许引用已删除的题目
        if (new HashSet<>(item.getConditionKeys()).size() != item.getConditionKeys().size()) {
            throw exception(SETTING_INVALID, "公开查询「" + item.getName() + "」的条件题重复");
        }
        for (String questionKey : item.getConditionKeys()) {
            SurveyQuestion question = questionMap.get(questionKey);
            if (Boolean.TRUE.equals(item.getEnabled())
                    && (question == null || !SurveyQuestionTypeEnum.isQueryCondition(question.getType()))) {
                throw exception(SETTING_INVALID, "公开查询「" + item.getName() + "」的条件题须为单行文本、数字、日期、单选或随机编号题");
            }
        }

        // 2.2 字段权限；已删除的题目不再保留
        Map<String, Integer> fields = new LinkedHashMap<>();
        item.getFields().forEach((questionKey, permission) -> {
            SurveyQuestion question = questionMap.get(questionKey);
            if (question == null || !SurveySchemaUtils.isAnswerable(question.getType())) {
                return;
            }
            if (!ArrayUtil.contains(SurveyShareQueryFieldPermissionEnum.ARRAYS, permission)) {
                throw exception(SETTING_INVALID, "公开查询「" + item.getName() + "」的字段权限不正确");
            }
            boolean writable = SurveyShareQueryFieldPermissionEnum.WRITE.getPermission().equals(permission);
            if (writable && !SurveyShareQueryUtils.isWritable(question)) {
                throw exception(SETTING_INVALID, "上传、签名与公式题不能设为可修改");
            }
            // 条件题修改后会查不到答卷，或匹配到他人的查询条件
            if (writable && item.getConditionKeys().contains(questionKey)) {
                throw exception(SETTING_INVALID, "公开查询「" + item.getName() + "」的条件题不能设为可修改");
            }
            fields.put(questionKey, permission);
        });

        // 3. 查询码包含问卷短码，公开端先按短码定位问卷
        String queryCode = oldQuery != null ? oldQuery.getQueryCode()
                : survey.getCode() + "_" + RandomUtil.randomString(QUERY_CODE_RANDOM_LENGTH);
        String oldPassword = oldQuery != null ? oldQuery.getPassword() : null;
        SurveyDO.ShareQuery shareQuery = new SurveyDO.ShareQuery().setQueryCode(queryCode)
                .setName(item.getName()).setEnabled(item.getEnabled())
                .setPassword(mergeSecret(oldPassword, item.getPassword()))
                .setStartTime(item.getStartTime()).setEndTime(item.getEndTime())
                .setConditionKeys(item.getConditionKeys()).setFields(fields).setAllowUpdate(item.getAllowUpdate());
        if (Boolean.TRUE.equals(shareQuery.getEnabled())) {
            validateAllowUpdate(shareQuery);
        }
        validatePassword(oldPassword, item.getPassword());
        return shareQuery;
    }

    /**
     * 校验允许自助修改的公开查询；单个条件容易被猜中，须再加一个条件或密码
     *
     * @param shareQuery 公开查询
     */
    public static void validateAllowUpdate(SurveyDO.ShareQuery shareQuery) {
        if (Boolean.TRUE.equals(shareQuery.getAllowUpdate())
                && shareQuery.getConditionKeys().size() < 2 && StrUtil.isBlank(shareQuery.getPassword())) {
            throw exception(SETTING_INVALID, "公开查询「" + shareQuery.getName() + "」允许修改时，须至少设置 2 道条件题或查询密码");
        }
    }

    /**
     * 判断是否仅停用或原样保留已有的公开查询；重新启用不在此列，需要完整校验
     */
    private static boolean isRetained(SurveyDO.ShareQuery oldQuery,
                                      SurveySettingUpdateShareQueriesReqVO.ShareQuery item) {
        if (oldQuery == null || item.getPassword() != null) {
            return false;
        }
        if (Boolean.TRUE.equals(item.getEnabled()) && !Boolean.TRUE.equals(oldQuery.getEnabled())) {
            return false;
        }
        return Objects.equals(oldQuery.getName(), item.getName())
                && Objects.equals(oldQuery.getStartTime(), item.getStartTime())
                && Objects.equals(oldQuery.getEndTime(), item.getEndTime())
                && Objects.equals(oldQuery.getConditionKeys(), item.getConditionKeys())
                && Objects.equals(oldQuery.getFields(), item.getFields())
                && Objects.equals(oldQuery.getAllowUpdate(), item.getAllowUpdate());
    }

    /**
     * 校验访问密码、查询密码的长度；为空表示不设密码或不修改，与原值相同时不校验，避免较短的旧密码拦截其它设置的保存
     *
     * @param oldPassword 原密码，可为空
     * @param password 新密码，可为空
     */
    public static void validatePassword(String oldPassword, String password) {
        if (StrUtil.isNotEmpty(password) && password.length() < PASSWORD_MIN_LENGTH
                && ObjUtil.notEqual(password, oldPassword)) {
            throw exception(SETTING_INVALID, "密码长度不能少于 " + PASSWORD_MIN_LENGTH + " 位");
        }
    }

    /**
     * 合并访问密码、查询密码
     *
     * @param oldValue 原值
     * @param value 新值，null 为不修改，空串为清除
     * @return 合并后的值
     */
    public static String mergeSecret(String oldValue, String value) {
        return value == null ? oldValue : StrUtil.emptyToNull(value);
    }

}

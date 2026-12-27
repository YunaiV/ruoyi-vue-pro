package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyIpLimitPeriodEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;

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
     * 渠道码的格式：2 至 16 位小写字母、数字、下划线或中划线
     */
    private static final Pattern CHANNEL_CODE_PATTERN = Pattern.compile("^[a-z0-9_-]{2,16}$");
    /**
     * 渠道名的最大长度
     */
    private static final int CHANNEL_NAME_MAX_LENGTH = 50;
    /**
     * 单份问卷的渠道数量上限
     */
    private static final int CHANNEL_MAX_COUNT = 50;

    /**
     * 关闭提示、提交后感谢语的最大长度，超长时截断
     */
    private static final int MESSAGE_MAX_LENGTH = 2000;

    /**
     * 获得收集设置，未设置过时返回空对象
     */
    public static SurveyDO.Collect getCollect(SurveyDO survey) {
        return survey.getCollect() != null ? survey.getCollect() : new SurveyDO.Collect();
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
     * 构建可迁移到其他问卷的收集设置：去掉访问密码，不合法的取值恢复默认
     *
     * @param collect 收集设置，可能来自备份文件；不会被修改
     * @return 新的收集设置
     */
    public static SurveyDO.Collect buildPortableCollect(SurveyDO.Collect collect) {
        // 1. 没有收集设置时，只保留默认的感谢页
        SurveyDO.Collect result = new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.THANKS.getType());
        if (collect == null) {
            return result;
        }

        // 2. 复制开关与文案；访问密码不复制，文案重新清洗
        result.setCaptchaEnabled(Boolean.TRUE.equals(collect.getCaptchaEnabled()))
                .setOwnerMailEnabled(Boolean.TRUE.equals(collect.getOwnerMailEnabled()))
                .setClosedMessage(cleanMessage(collect.getClosedMessage()))
                .setResultMessage(cleanMessage(collect.getResultMessage()));

        // 3. 复制单 IP 限填；周期与次数都合法时才生效
        if (ArrayUtil.contains(SurveyIpLimitPeriodEnum.ARRAYS, collect.getIpLimitPeriod())
                && collect.getIpLimitCount() != null && collect.getIpLimitCount() > 0) {
            result.setIpLimitPeriod(collect.getIpLimitPeriod()).setIpLimitCount(collect.getIpLimitCount());
        }

        // 4.1 复制跳转地址；只接受 http(s) 地址
        boolean redirectValid = HttpUtils.isHttpUrl(collect.getRedirectUrl());
        if (redirectValid) {
            result.setRedirectUrl(collect.getRedirectUrl());
        }
        // 4.2 复制结果页类型；选择跳转但地址不合法时，保持默认的感谢页
        if (ArrayUtil.contains(SurveyResultTypeEnum.ARRAYS, collect.getResultType())
                && (redirectValid || ObjUtil.notEqual(collect.getResultType(), SurveyResultTypeEnum.REDIRECT.getType()))) {
            result.setResultType(collect.getResultType());
        }
        return result;
    }

    /**
     * 清理来自备份文件的渠道：去掉不合法与系统保留的渠道，重复时保留第一个
     *
     * @param channels 渠道列表，可为空
     * @return 新的渠道列表
     */
    public static List<SurveyDO.Channel> cleanChannels(List<SurveyDO.Channel> channels) {
        Set<String> codes = new HashSet<>();
        List<SurveyDO.Channel> result = filterList(channels, channel -> channel != null && channel.getCode() != null
                && CHANNEL_CODE_PATTERN.matcher(channel.getCode()).matches() && !isReservedChannel(channel.getCode())
                && StrUtil.isNotBlank(channel.getName()) && channel.getName().length() <= CHANNEL_NAME_MAX_LENGTH
                && codes.add(channel.getCode()));
        return new ArrayList<>(CollUtil.sub(result, 0, CHANNEL_MAX_COUNT));
    }

    /**
     * 截断并清洗提示文案
     */
    private static String cleanMessage(String message) {
        return SurveyContentUtils.cleanHtml(StrUtil.maxLength(message, MESSAGE_MAX_LENGTH));
    }

}

package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import lombok.experimental.UtilityClass;

/**
 * 问卷前端页面地址工具类
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyUrlUtils {

    /**
     * 构建公开填报页的地址
     *
     * @param baseUrl 管理后台地址
     * @param code 问卷短码
     * @param key 白名单对象的凭证，为空时地址不带凭证
     * @return 地址
     */
    // TODO @AI：ch、k 这种，是不是应该有地方枚举起来噢？包括下面的 url，应该有个字符串？然后 format 出来？
    public static String buildShareUrl(String baseUrl, String code, String key) {
        return StrUtil.removeSuffix(baseUrl, "/") + "/survey/share/" + code + "?ch=" + SurveySettingUtils.CHANNEL_MAIL
                + (StrUtil.isNotEmpty(key) ? "&k=" + HttpUtils.encodeUtf8(key) : "");
    }

    /**
     * 构建员工填报页的地址，需要登录
     *
     * @param baseUrl 管理后台地址
     * @param surveyId 问卷编号
     * @return 地址
     */
    public static String buildFillUrl(String baseUrl, Long surveyId) {
        return StrUtil.removeSuffix(baseUrl, "/") + "/survey/my/fill/" + surveyId;
    }

    /**
     * 构建问卷工作区数据页的地址
     *
     * @param baseUrl 管理后台地址
     * @param surveyId 问卷编号
     * @return 地址
     */
    public static String buildDataUrl(String baseUrl, Long surveyId) {
        return StrUtil.removeSuffix(baseUrl, "/") + "/survey/workspace/" + surveyId + "?tab=data";
    }

}

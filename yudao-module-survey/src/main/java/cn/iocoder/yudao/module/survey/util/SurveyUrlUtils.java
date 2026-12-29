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
     * 查询参数名：渠道码
     */
    private static final String PARAM_CHANNEL = "ch";
    /**
     * 查询参数名：白名单对象的凭证
     */
    private static final String PARAM_KEY = "k";

    /**
     * 公开填报页的地址模板，参数依次为管理后台地址、问卷短码、渠道码
     */
    private static final String SHARE_URL_TEMPLATE = "{}/survey/share/{}?" + PARAM_CHANNEL + "={}";
    /**
     * 员工填报页的地址模板，参数依次为管理后台地址、问卷编号
     */
    private static final String FILL_URL_TEMPLATE = "{}/survey/my/answer/{}";
    /**
     * 问卷工作区数据页的地址模板，参数依次为管理后台地址、问卷编号
     */
    private static final String DATA_URL_TEMPLATE = "{}/survey/survey/detail/{}?tab=data";

    /**
     * 构建公开填报页的地址
     *
     * @param baseUrl 管理后台地址
     * @param code 问卷短码
     * @param key 白名单对象的凭证，为空时地址不带凭证
     * @return 地址
     */
    // TODO DONE @AI：ch、k 这种，是不是应该有地方枚举起来噢？包括下面的 url，应该有个字符串？然后 format 出来？；已抽取参数名与地址模板常量，使用 StrUtil.format 生成
    public static String buildShareUrl(String baseUrl, String code, String key) {
        String url = StrUtil.format(SHARE_URL_TEMPLATE,
                StrUtil.removeSuffix(baseUrl, "/"), code, SurveySettingUtils.CHANNEL_MAIL);
        return StrUtil.isEmpty(key) ? url : url + "&" + PARAM_KEY + "=" + HttpUtils.encodeUtf8(key);
    }

    /**
     * 构建员工填报页的地址，需要登录
     *
     * @param baseUrl 管理后台地址
     * @param surveyId 问卷编号
     * @return 地址
     */
    public static String buildFillUrl(String baseUrl, Long surveyId) {
        return StrUtil.format(FILL_URL_TEMPLATE, StrUtil.removeSuffix(baseUrl, "/"), surveyId);
    }

    /**
     * 构建问卷工作区数据页的地址
     *
     * @param baseUrl 管理后台地址
     * @param surveyId 问卷编号
     * @return 地址
     */
    public static String buildDataUrl(String baseUrl, Long surveyId) {
        return StrUtil.format(DATA_URL_TEMPLATE, StrUtil.removeSuffix(baseUrl, "/"), surveyId);
    }

}

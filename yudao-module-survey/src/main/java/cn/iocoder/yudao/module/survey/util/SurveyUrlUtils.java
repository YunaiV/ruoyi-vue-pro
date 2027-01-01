package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;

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
     * 查询参数名：提交后跳转时携带的答卷编号
     */
    private static final String PARAM_ANSWER_ID = "dataId";

    /**
     * 公开填报页的地址模板，参数依次为管理后台地址、问卷短码、渠道码
     */
    private static final String SHARE_URL_TEMPLATE = "{}/survey/share/{}?" + PARAM_CHANNEL + "={}";
    /**
     * 员工填报页的地址模板，参数依次为管理后台地址、问卷编号
     */
    private static final String FILL_URL_TEMPLATE = "{}/survey/portal/answer?id={}";
    /**
     * 问卷工作区数据页的地址模板，参数依次为管理后台地址、问卷编号
     */
    private static final String DATA_URL_TEMPLATE = "{}/survey/survey/detail?id={}&tab=data";

    /**
     * 判断地址能否用于页面中的图片或跳转链接：只允许 http(s) 地址与站内相对地址，禁止 javascript: 等协议
     *
     * @param url 地址
     * @return 是否安全；地址为空时返回 false
     */
    public static boolean isSafeUrl(String url) {
        return HttpUtils.isHttpOrRelativeUrl(url);
    }

    /**
     * 构建公开填报页的地址
     *
     * @param baseUrl 管理后台地址
     * @param code 问卷短码
     * @param key 白名单对象的凭证，为空时地址不带凭证
     * @return 地址
     */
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

    /**
     * 向跳转地址追加答卷编号；地址由用户填写，其余部分保持原样，不重新编码
     *
     * @param url 跳转地址
     * @param answerId 答卷编号
     * @return 追加后的地址；已有同名参数时替换
     */
    public static String appendAnswerId(String url, Long answerId) {
        // 1. 拆分地址；参数须放在锚点之前，否则目标站点收不到
        int hashIndex = url.indexOf('#');
        String hash = hashIndex >= 0 ? url.substring(hashIndex) : "";
        String address = hashIndex >= 0 ? url.substring(0, hashIndex) : url;
        String path = StrUtil.subBefore(address, "?", false);
        String query = StrUtil.subAfter(address, "?", false);

        // 2. 去掉已有的同名参数，再追加
        List<String> params = new ArrayList<>(filterList(StrUtil.split(query, "&"), param -> StrUtil.isNotEmpty(param)
                && !PARAM_ANSWER_ID.equals(StrUtil.subBefore(param, "=", false))));
        params.add(PARAM_ANSWER_ID + "=" + answerId);
        return path + "?" + String.join("&", params) + hash;
    }

}

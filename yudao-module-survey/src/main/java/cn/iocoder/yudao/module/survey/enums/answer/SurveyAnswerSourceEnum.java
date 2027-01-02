package cn.iocoder.yudao.module.survey.enums.answer;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 答卷来源枚举
 *
 * 来源没有单独落库，由提交标识的前缀区分；填写人传入的提交标识只允许字母、数字与短横线，无法伪造带冒号的前缀
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyAnswerSourceEnum {

    SUBMIT("submit", "正常填报", null),
    ADMIN("admin", "后台补录", "adm:"),
    IMPORT("import", "批量导入", "imp:");

    /**
     * 来源
     */
    private final String source;
    /**
     * 名字
     */
    private final String name;
    /**
     * 提交标识的前缀，正常填报没有前缀
     */
    private final String prefix;

    /**
     * 按提交标识获得来源
     *
     * @param clientAnswerId 提交标识
     * @return 来源；没有前缀时为正常填报
     */
    public static SurveyAnswerSourceEnum ofClientAnswerId(String clientAnswerId) {
        SurveyAnswerSourceEnum source = ArrayUtil.firstMatch(item -> item.getPrefix() != null
                && StrUtil.startWith(clientAnswerId, item.getPrefix()), values());
        return source != null ? source : SUBMIT;
    }

}

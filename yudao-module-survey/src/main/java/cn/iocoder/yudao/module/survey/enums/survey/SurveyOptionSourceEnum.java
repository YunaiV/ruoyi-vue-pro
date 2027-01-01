package cn.iocoder.yudao.module.survey.enums.survey;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷题目的选项来源枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyOptionSourceEnum implements ArrayValuable<String> {

    STATIC("static", "静态选项"),
    DICT("dict", "系统字典"),
    HTTP("http", "外部接口");

    public static final String[] ARRAYS = Arrays.stream(values()).map(SurveyOptionSourceEnum::getSource).toArray(String[]::new);

    /**
     * 选项来源
     */
    private final String source;
    /**
     * 名字
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    /**
     * 获得选项来源，为空时是静态选项
     *
     * @param source 选项来源
     * @return 选项来源枚举，不支持时返回 null
     */
    public static SurveyOptionSourceEnum of(String source) {
        return StrUtil.isEmpty(source) ? STATIC
                : ArrayUtil.firstMatch(item -> item.getSource().equals(source), values());
    }

}

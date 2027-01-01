package cn.iocoder.yudao.module.survey.enums.survey;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷日期题的填写粒度枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyDateGranularityEnum implements ArrayValuable<String> {

    YEAR("year", "年", "yyyy", "2026"),
    MONTH("month", "年月", "yyyy-MM", "2026-01"),
    DATE("date", "年月日", "yyyy-MM-dd", "2026-01-31"),
    DATETIME("datetime", "年月日时分秒", "yyyy-MM-dd HH:mm:ss", "2026-01-31 09:30:00");

    public static final String[] ARRAYS = Arrays.stream(values()).map(SurveyDateGranularityEnum::getGranularity).toArray(String[]::new);

    /**
     * 粒度
     */
    private final String granularity;
    /**
     * 名字
     */
    private final String name;
    /**
     * 答案的日期格式
     */
    private final String pattern;
    /**
     * 符合格式的示例，用于填写说明
     */
    private final String example;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    /**
     * 获得填写粒度，为空时是年月日
     *
     * @param granularity 粒度
     * @return 填写粒度枚举，不支持时返回 null
     */
    public static SurveyDateGranularityEnum of(String granularity) {
        return StrUtil.isEmpty(granularity) ? DATE
                : ArrayUtil.firstMatch(item -> item.getGranularity().equals(granularity), values());
    }

}

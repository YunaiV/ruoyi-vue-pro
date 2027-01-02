package cn.iocoder.yudao.module.survey.enums.answer;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 答卷导出格式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyAnswerExportFormatEnum implements ArrayValuable<String> {

    EXCEL("excel", "Excel"),
    CSV("csv", "CSV"),
    ZIP("zip", "Excel + 附件压缩包"),
    SPSS("spss", "SPSS（CSV + 语法脚本）");

    public static final String[] ARRAYS = Arrays.stream(values()).map(SurveyAnswerExportFormatEnum::getFormat).toArray(String[]::new);

    /**
     * 格式
     */
    private final String format;
    /**
     * 名字
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}

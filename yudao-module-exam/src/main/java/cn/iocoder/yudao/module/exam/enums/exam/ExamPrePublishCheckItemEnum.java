package cn.iocoder.yudao.module.exam.enums.exam;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 考前体检的检查项枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ExamPrePublishCheckItemEnum implements ArrayValuable<Integer> {

    PAPER(1, "关联试卷"),
    PAPER_STOCK(2, "随机组卷库存"),
    SCORE(3, "分值与及格线"),
    TIME(4, "时间窗口"),
    CANDIDATE(5, "参考人员"),
    MARKER(6, "主观题阅卷人"),
    CERTIFICATE_TEMPLATE(7, "证书模板");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ExamPrePublishCheckItemEnum::getType)
            .toArray(Integer[]::new);

    /**
     * 类型
     */
    private final Integer type;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}

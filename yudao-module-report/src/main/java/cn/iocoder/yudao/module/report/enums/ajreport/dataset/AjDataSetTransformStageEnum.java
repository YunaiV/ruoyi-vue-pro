package cn.iocoder.yudao.module.report.enums.ajreport.dataset;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AJ-Report 数据集的数据转换阶段
 *
 * AJ 原版只有查询后的结果转换；前置处理参考 AJ-Report Pro 的 execute_type（before、after），取值相同
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AjDataSetTransformStageEnum implements ArrayValuable<String> {

    /**
     * 前置处理：查询前执行，输入、输出都是查询参数；只支持 js、javaBean 脚本
     */
    BEFORE("before", "前置处理"),
    /**
     * 后置转换：查询后转换数据行，即 AJ 原版的数据转换
     */
    AFTER("after", "后置转换");

    /**
     * 全部阶段值
     */
    public static final String[] ARRAYS = Arrays.stream(values()).map(AjDataSetTransformStageEnum::getStage).toArray(String[]::new);

    /**
     * 阶段
     */
    private final String stage;
    /**
     * 名称
     */
    private final String name;

    /**
     * 规范化阶段：空白（旧数据、原版导入的定义）按后置
     *
     * @param stage 阶段，可为空
     * @return 阶段；不是已知取值时为 null
     */
    public static AjDataSetTransformStageEnum of(String stage) {
        if (StrUtil.isBlank(stage)) {
            return AFTER;
        }
        return Arrays.stream(values()).filter(item -> item.stage.equals(stage)).findFirst().orElse(null);
    }

    public static boolean isBefore(String stage) {
        return of(stage) == BEFORE;
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

}

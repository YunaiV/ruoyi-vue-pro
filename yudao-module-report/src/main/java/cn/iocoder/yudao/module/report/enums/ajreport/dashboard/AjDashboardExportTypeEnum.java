package cn.iocoder.yudao.module.report.enums.ajreport.dashboard;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AJ 大屏 ZIP 的导出方式，取值是导出接口的 showDataSet 参数
 *
 * 0、1 同 AJ-Report 的 showDataSet；2 是本项目加的完整包，额外带 dataset.json，需要数据集查询权限。
 * 其他取值不支持，不按完整包处理
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AjDashboardExportTypeEnum implements ArrayValuable<Integer> {

    /**
     * 不包含数据集：组件的 dataType 置为 staticData，同 AJ-Report showDataSet=0，适合跨系统
     */
    STATIC(0, "不包含数据集"),
    /**
     * 包含数据集：保留组件的动态数据集引用和配置，不带数据集定义，同 AJ-Report showDataSet=1（默认），适合当前系统
     */
    DYNAMIC(1, "包含数据集"),
    /**
     * 完整包：在「包含数据集」的基础上，附带组件引用的数据集定义 dataset.json（不含数据源的连接配置）
     */
    WITH_DATA_SET(2, "完整包");

    /**
     * 全部类型值
     */
    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AjDashboardExportTypeEnum::getType).toArray(Integer[]::new);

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

    public static AjDashboardExportTypeEnum of(Integer type) {
        return Arrays.stream(values()).filter(item -> item.type.equals(type)).findFirst().orElse(null);
    }

}

package cn.iocoder.yudao.module.report.enums.ajreport.dashboard;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AJ 大屏的适配方式：查看器（后台预览、匿名分享）按它把设计尺寸的大屏铺到浏览器视口
 *
 * 取值同前端 AJ_DASHBOARD_FIT_MODE；库里 fit_mode 列默认 {@link #CONTAIN}，新建大屏不传时由列默认值写入。
 * 查看页的查询参数 ajDashboardFit 只覆盖本次查看，由前端处理，不经过这里，也不保存
 *
 * @author HUIHUI
 */
@Getter
@AllArgsConstructor
public enum AjDashboardFitModeEnum implements ArrayValuable<Integer> {

    /**
     * 等比居中：按宽高中较小的比例缩放，完整显示，留边居中
     */
    CONTAIN(1, "等比居中"),
    /**
     * 定宽滚动：宽度铺满视口，高度等比，超出时纵向滚动
     */
    WIDTH(2, "定宽滚动"),
    /**
     * 定高滚动：高度铺满视口，宽度等比，超出时横向滚动
     */
    HEIGHT(3, "定高滚动"),
    /**
     * 拉伸铺满：宽高分别缩放到视口，不保持比例
     */
    FILL(4, "拉伸铺满"),
    /**
     * 宽度自适应：不缩放，组件左边距、宽度按视口宽度同比伸缩，上边距、高度和字号保持设计值，超出时纵向滚动
     */
    FLUID(5, "宽度自适应");

    /**
     * 全部适配模式值
     */
    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AjDashboardFitModeEnum::getMode).toArray(Integer[]::new);

    /**
     * 适配方式
     */
    private final Integer mode;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}

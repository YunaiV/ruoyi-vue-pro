package cn.iocoder.yudao.module.report.enums.ajreport.dashboard;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AJ 大屏的适配方式：查看器（后台预览、匿名分享）按它把设计尺寸的大屏铺到浏览器视口
 *
 * 取值同前端 AJ_DASHBOARD_FIT_MODE；没有保存过（旧大屏、AJ-Report 导出的文件）按 {@link #CONTAIN}。
 * 查看页的查询参数 ajDashboardFit 只覆盖本次查看，由前端处理，不经过这里，也不保存
 *
 * @author HUIHUI
 */
@Getter
@AllArgsConstructor
public enum AjDashboardFitModeEnum implements ArrayValuable<String> {

    /**
     * 等比居中：按宽高中较小的比例缩放，完整显示，留边居中
     */
    CONTAIN("contain", "等比居中"),
    /**
     * 定宽滚动：宽度铺满视口，高度等比，超出时纵向滚动
     */
    WIDTH("width", "定宽滚动"),
    /**
     * 定高滚动：高度铺满视口，宽度等比，超出时横向滚动
     */
    HEIGHT("height", "定高滚动"),
    /**
     * 拉伸铺满：宽高分别缩放到视口，不保持比例
     */
    FILL("fill", "拉伸铺满");

    public static final String[] ARRAYS = Arrays.stream(values()).map(AjDashboardFitModeEnum::getMode).toArray(String[]::new);

    /**
     * 适配方式
     */
    private final String mode;
    /**
     * 名称
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    /**
     * 取适配方式，为空时按默认的 {@link #CONTAIN}
     *
     * 不认识的取值原样返回，由保存接口、导入的 VO 校验拒绝，这里不静默改写
     */
    public static String defaultIfBlank(String mode) {
        return StrUtil.isBlank(mode) ? CONTAIN.mode : mode;
    }

}

package cn.iocoder.yudao.module.report.enums.ajreport.dashboard;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;

/**
 * AJ 大屏里带图片的组件类型：导出时打包其中的图片，导入时重新上传并替换地址
 *
 * 类型、图片键名都是前端设计器保存在组件 setup 里的值，不能改；imageAdress 是 AJ-Report 前端的拼写
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AjDashboardImageWidgetEnum {

    /**
     * 图片组件
     */
    IMAGE("widget-image", Arrays.asList("imageAdress")),
    /**
     * 轮播图片组件：源里未启用，迁入时补齐为 image1 ~ image6 六个图片槽位
     */
    SLIDER("widget-slider", Arrays.asList("image1", "image2", "image3", "image4", "image5", "image6"));

    /**
     * 组件类型
     */
    private final String type;
    /**
     * setup 里存图片地址的键
     */
    private final List<String> imageKeys;

    public static AjDashboardImageWidgetEnum of(String type) {
        return Arrays.stream(values()).filter(item -> item.type.equals(type)).findFirst().orElse(null);
    }

}

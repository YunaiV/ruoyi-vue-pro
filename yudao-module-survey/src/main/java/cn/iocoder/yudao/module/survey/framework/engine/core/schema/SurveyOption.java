package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import lombok.Data;

import java.util.List;

/**
 * 问卷选项
 *
 * @author 芋道源码
 */
@Data
public class SurveyOption {

    /**
     * 选项 Key
     */
    private String key;
    /**
     * 选项文案
     */
    private String label;
    /**
     * 选项补充说明，纯文本；仅单选、多选、图片单选、图片多选的静态选项展示
     */
    private String description;
    /**
     * 选项图片地址
     */
    private String image;
    /**
     * 是否为「其他」补充项
     */
    private Boolean other;
    /**
     * 是否与其他选项互斥
     */
    private Boolean exclusive;
    /**
     * 热区左上角的横坐标，占底图宽度的百分比；x、y、w、h 仅用于图片热点
     */
    private Double x;
    /**
     * 热区左上角的纵坐标，占底图高度的百分比
     */
    private Double y;
    /**
     * 热区宽度，占底图宽度的百分比
     */
    private Double w;
    /**
     * 热区高度，占底图高度的百分比
     */
    private Double h;
    /**
     * 级联下级选项
     */
    private List<SurveyOption> children;
    /**
     * 动态选项是否已停用或删除；查看历史答卷时实时标记，不持久化
     */
    private Boolean removed;

}

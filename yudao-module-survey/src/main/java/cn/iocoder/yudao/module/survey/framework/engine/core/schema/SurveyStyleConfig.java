package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import lombok.Data;

import java.util.List;

/**
 * 问卷外观配置
 *
 * @author 芋道源码
 */
@Data
public class SurveyStyleConfig {

    /**
     * 主题 Key
     */
    private String theme;
    /**
     * 主色
     */
    private String primaryColor;
    /**
     * 进度条颜色
     */
    private String progressColor;
    /**
     * 背景色
     */
    private String backgroundColor;
    /**
     * 背景图
     */
    private String backgroundImage;
    /**
     * 背景图模式：cover、repeat、fixed
     */
    private String backgroundMode;
    /**
     * 头图
     */
    private String headerImage;
    /**
     * 头图高度，80 至 400
     */
    private Integer headerHeight;
    /**
     * 页眉视频地址；设置后优先展示视频，头图作为视频封面
     */
    private String headerVideo;
    /**
     * Logo 地址
     */
    private String logoUrl;
    /**
     * Logo 位置
     */
    private String logoPosition;
    /**
     * 页脚文案
     */
    private String footerText;
    /**
     * 提交按钮文案，纯文本；NULL 表示使用默认文案「提交」
     */
    private String submitButtonText;
    /**
     * 是否显示题号
     */
    private Boolean showNumber;
    /**
     * 是否显示进度
     */
    private Boolean showProgress;
    /**
     * 是否显示题型标签
     */
    private Boolean showTypeLabel;
    /**
     * 是否显示问卷说明
     */
    private Boolean showDescription;
    /**
     * 分页模式：single 单页、page 按分页符、one_by_one 一题一页
     */
    private String paginationMode;
    /**
     * 是否显示答题卡（题目导航）；NULL 表示不显示
     */
    private Boolean answerSheetVisible;
    /**
     * 是否随机题目顺序
     */
    private Boolean shuffleQuestions;
    /**
     * 是否开启卷内随机抽题；NULL 表示不开启
     */
    private Boolean randomDrawEnabled;
    /**
     * 每次从随机池抽取的题数
     */
    private Integer randomDrawCount;
    /**
     * 固定必出的题目 Key；其余可作答的题目自动进入随机池
     */
    private List<String> fixedQuestionKeys;

}

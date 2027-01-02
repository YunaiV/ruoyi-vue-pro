package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import lombok.Data;

import java.util.Map;

/**
 * 外部接口的选项配置，固定以 GET 方式请求
 *
 * @author 芋道源码
 */
@Data
public class SurveyHttpOptionConfig {

    /**
     * 选项文案的默认字段名
     */
    public static final String DEFAULT_LABEL_FIELD = "label";
    /**
     * 选项 Key 的默认字段名
     */
    public static final String DEFAULT_VALUE_FIELD = "value";
    /**
     * 下级选项的默认字段名
     */
    public static final String DEFAULT_CHILDREN_FIELD = "children";

    /**
     * 接口地址
     */
    private String url;
    /**
     * 选项数组在响应中的路径，以 . 分隔，例如 data.list；为空时响应本身就是数组
     */
    private String dataPath;
    /**
     * 选项文案的字段名，为空时使用 {@link #DEFAULT_LABEL_FIELD}
     */
    private String labelField;
    /**
     * 选项 Key 的字段名，为空时使用 {@link #DEFAULT_VALUE_FIELD}
     */
    private String valueField;
    /**
     * 下级选项数组的字段名，仅级联题使用，为空时使用 {@link #DEFAULT_CHILDREN_FIELD}；其它题型固定为空，只读取一层
     */
    private String childrenField;
    /**
     * 自定义请求头，可能包含令牌，不能返回给填写者
     */
    private Map<String, String> headers;

}

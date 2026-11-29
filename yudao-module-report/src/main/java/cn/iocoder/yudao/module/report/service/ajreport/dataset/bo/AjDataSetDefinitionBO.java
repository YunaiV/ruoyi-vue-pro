package cn.iocoder.yudao.module.report.service.ajreport.dataset.bo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * AJ 数据集定义：大屏 ZIP 里 dataset.json 的一个元素，导出、导入、导入前的脚本权限预检共用
 *
 * 字段同新表（数据集、参数、转换）；可移植，不含编号、版本号、审计字段和数据源的连接配置。
 * 文件交换结构：多余的字段忽略，空值不写（不依赖 ObjectMapper 的全局配置）
 *
 * @author 芋道源码
 */
@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public class AjDataSetDefinitionBO {

    /**
     * 数据集编码
     */
    private String code;
    /**
     * 数据集名称
     */
    private String name;
    /**
     * 数据集描述
     */
    private String description;
    /**
     * 数据集类型：sql、http
     */
    private String type;
    /**
     * 数据源编码
     */
    private String sourceCode;
    /**
     * 查询语句：SQL，或 HTTP 数据集的请求信息 JSON
     */
    private String query;
    /**
     * 结果样例
     */
    private String sampleResult;
    /**
     * 状态：0 开启、1 关闭；导入时缺省为开启
     */
    private Integer status;
    /**
     * 结果缓存时长，单位：秒；缺省按 0（不缓存）
     */
    private Integer cacheTime;
    /**
     * 查询参数；缺省按空列表处理，元素不能为 null
     */
    private List<Param> dataSetParams;
    /**
     * 数据转换；缺省按空列表处理，元素不能为 null
     */
    private List<Transform> dataSetTransforms;

    /**
     * 查询参数
     */
    @Data
    @Accessors(chain = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Param {

        /**
         * 参数名
         */
        private String name;
        /**
         * 参数描述
         */
        private String description;
        /**
         * 参数类型
         */
        private String type;
        /**
         * 示例值
         */
        private String sampleValue;
        /**
         * 是否必填；导入时缺省为必填
         */
        private Boolean required;
        /**
         * JS 校验脚本
         */
        private String validationScript;
        /**
         * 排序；导入时按它升序排列后从 1 重新编号
         */
        private Integer sort;

    }

    /**
     * 数据转换
     */
    @Data
    @Accessors(chain = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Transform {

        /**
         * 转换类型：js、javaBean、dict
         */
        private String type;
        /**
         * 转换脚本或字典配置
         */
        private String transformScript;
        /**
         * 执行阶段：before、after；AJ 原版的定义没有这个键，导入时按后置
         */
        private String stage;
        /**
         * 排序；导入时按它升序排列后从 1 重新编号
         */
        private Integer sort;

    }

}

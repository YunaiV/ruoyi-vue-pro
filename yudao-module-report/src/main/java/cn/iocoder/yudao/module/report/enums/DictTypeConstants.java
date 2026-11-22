package cn.iocoder.yudao.module.report.enums;

import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTransformTypeEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTypeEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;

/**
 * Report 字典类型的枚举类
 *
 * @author 芋道源码
 */
public interface DictTypeConstants {

    /**
     * AJ 数据源类型：只提供名称、排序、启用状态；取值必须是 {@link AjDataSourceTypeEnum} 的子集，执行时仍以枚举为准
     */
    String AJ_DATA_SOURCE_TYPE = "report_aj_data_source_type";
    /**
     * AJ 数据集类型：取值必须是 {@link AjDataSetTypeEnum} 的子集
     */
    String AJ_DATA_SET_TYPE = "report_aj_data_set_type";
    /**
     * AJ 数据转换类型：取值必须是 {@link AjDataSetTransformTypeEnum} 的子集；是否脚本仍以枚举为准
     */
    String AJ_DATA_SET_TRANSFORM_TYPE = "report_aj_data_set_transform_type";
    /**
     * AJ 报表类型：取值必须是 {@link AjReportTypeEnum} 的子集
     */
    String AJ_REPORT_TYPE = "report_aj_report_type";

}

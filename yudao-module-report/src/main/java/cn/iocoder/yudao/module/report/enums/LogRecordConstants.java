package cn.iocoder.yudao.module.report.enums;

/**
 * 报表模块的操作日志常量
 *
 * 注意：操作日志内容不要出现数据源的连接配置（含口令、请求头）
 *
 * @author 芋道源码
 */
public interface LogRecordConstants {

    // ======================= AJ_DATA_SOURCE 数据源 =======================

    String AJ_DATA_SOURCE_TYPE = "AJ 数据源";
    String AJ_DATA_SOURCE_CREATE_SUB_TYPE = "创建数据源";
    String AJ_DATA_SOURCE_CREATE_SUCCESS = "创建了数据源【{{#dataSource.name}}】（{{#dataSource.code}}）";
    String AJ_DATA_SOURCE_UPDATE_SUB_TYPE = "更新数据源";
    String AJ_DATA_SOURCE_UPDATE_SUCCESS = "更新了数据源【{{#dataSource.name}}】（{{#dataSource.code}}）";
    String AJ_DATA_SOURCE_DELETE_SUB_TYPE = "删除数据源";
    String AJ_DATA_SOURCE_DELETE_SUCCESS = "删除了数据源【{{#dataSource.name}}】（{{#dataSource.code}}）";

    // ======================= AJ_DATA_SET 数据集 =======================

    String AJ_DATA_SET_TYPE = "AJ 数据集";
    String AJ_DATA_SET_CREATE_SUB_TYPE = "创建数据集";
    String AJ_DATA_SET_CREATE_SUCCESS = "创建了数据集【{{#dataSet.name}}】（{{#dataSet.code}}）";
    String AJ_DATA_SET_UPDATE_SUB_TYPE = "更新数据集";
    String AJ_DATA_SET_UPDATE_SUCCESS = "更新了数据集【{{#dataSet.name}}】（{{#dataSet.code}}）";
    String AJ_DATA_SET_DELETE_SUB_TYPE = "删除数据集";
    String AJ_DATA_SET_DELETE_SUCCESS = "删除了数据集【{{#dataSet.name}}】（{{#dataSet.code}}）";
    String AJ_DATA_SET_COPY_SUB_TYPE = "复制数据集";
    String AJ_DATA_SET_COPY_SUCCESS = "复制数据集【{{#sourceDataSet.name}}】（{{#sourceDataSet.code}}）为【{{#dataSet.name}}】（{{#dataSet.code}}）";

}

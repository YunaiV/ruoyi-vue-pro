package cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AJ 数据集 DO
 *
 * @author 芋道源码
 */
@TableName("report_aj_data_set")
@KeySequence("report_aj_data_set_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AjDataSetDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 数据集编码，唯一，创建后不可修改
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
     * 数据集类型
     *
     * 枚举 {@link AjDataSetTypeEnum}；决定 {@link #query} 的格式和取数方式
     */
    private String type;
    /**
     * 数据源编码，http 类型为空
     *
     * 关联 {@link AjDataSourceDO#getCode()}
     */
    private String sourceCode;
    /**
     * 查询内容
     *
     * sql 类型为查询 SQL，可含 ${参数名}；
     * http 类型为请求信息 JSON（apiUrl、method、header、body）
     */
    private String query;
    /**
     * 结果样例 JSON，只保留第一行，用于设计器列出可选字段
     */
    private String sampleResult;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}；关闭的数据集不出现在精简列表里
     */
    private Integer status;
    /**
     * 结果缓存时长，单位：秒；0 表示不缓存（默认）
     *
     * 对应 AJ-Report Pro 的 cache_time（Pro 只有字段、取数链没有使用）。生效范围见 AjDataSetResultCache
     */
    private Integer cacheTime;
    /**
     * 版本号，乐观锁
     */
    @Version
    private Integer version;

}

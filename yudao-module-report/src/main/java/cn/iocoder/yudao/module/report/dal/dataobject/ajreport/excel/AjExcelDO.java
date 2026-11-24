package cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.*;

/**
 * AJ Excel 报表 DO
 *
 * 与报表一对一，按报表编码关联；保存时锁定报表行，保证同一报表只有一条未删除的内容，不建唯一索引
 * 没有状态列，是否可用以报表的状态为准
 *
 * @author 芋道源码
 */
@TableName("report_aj_excel")
@KeySequence("report_aj_excel_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@TenantIgnore
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AjExcelDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 报表编码
     *
     * 关联 {@link AjReportDO#getCode()}
     */
    private String reportCode;
    // TODO @AI：希望改成 List 格式，更符合项目的风格，看看成本多高。
    // 待人工：成本评估。库里是 AJ 原有的竖线格式 a|b，项目的 StringListTypeHandler 用逗号，直接套用要迁移已有数据；
    // 不迁数据就得新增竖线分隔的 TypeHandler，并给 DO 开 autoResultMap，再改 AjExcelServiceImpl 的拆分拼接（parseSetCodes 等）及相关测试；
    // 前端协议仍是 a|b 字符串，VO 不变。改动面中等、收益只在 DO 层，是否改请确认
    // TODO @AI：前后端都改了！一次性！
    /**
     * 引用的数据集编码串，持久化为竖线分隔的字符串，例如 a|b
     *
     * 每个编码关联 {@link AjDataSetDO#getCode()}，取数只允许这些数据集；多值由 Service、VO 拆分解析
     */
    private String setCodes;
    /**
     * 数据集查询参数 JSON，格式 {数据集编码: {参数名: 参数值}}
     *
     * 按数据集编码分组的对象，不是数组；预览、导出请求可以传入同格式的参数覆盖
     */
    private String setParam;
    /**
     * 表格内容 JSON（Luckysheet sheets）
     */
    private String content;
    /**
     * 版本号，乐观锁
     */
    @Version
    private Integer version;

}

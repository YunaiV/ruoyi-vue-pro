package cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.framework.mybatis.core.type.StringListTypeHandler;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.*;

import java.util.List;

/**
 * AJ Excel 报表 DO
 *
 * @author 芋道源码
 */
@TableName(value = "report_aj_excel", autoResultMap = true)
@KeySequence("report_aj_excel_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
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
    /**
     * 引用的数据集编码
     *
     * 每个编码关联 {@link AjDataSetDO#getCode()}，匿名分享取数只允许这些数据集；库里存为逗号分隔的字符串（例如 a,b）；
     * 读取时按宿主 {@link StringListTypeHandler} 切分并 Hutool trim，写入前由 VO 保证每个编码 trim 后不变、不含逗号
     */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> setCodes;
    /**
     * 数据集查询参数 JSON，格式 {数据集编码: {参数名: 参数值}}
     *
     * 按数据集编码分组的对象，不是数组；预览、导出请求可以传入同格式的参数覆盖
     */
    private String setParam;
    /**
     * 表格内容 JSON：Univer 工作簿快照，见 AjUniverSnapshotUtil（上游跟进 AF.24，原为 Luckysheet 的工作表数组）
     */
    private String content;
    /**
     * 版本号，乐观锁
     */
    @Version
    private Integer version;

}

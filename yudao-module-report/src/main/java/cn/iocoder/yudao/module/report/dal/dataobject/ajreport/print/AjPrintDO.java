package cn.iocoder.yudao.module.report.dal.dataobject.ajreport.print;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.report.framework.ajreport.core.print.AjPrintContentValidator;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.*;

/**
 * AJ 打印模板（HiPrint）DO
 *
 * 独立于 AJ 报表目录，不绑报表编码；模板只存版式与字段绑定，数据由调用方提供
 *
 * @author 芋道源码
 */
@TableName("report_aj_print")
@KeySequence("report_aj_print_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AjPrintDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 模板编码，同租户未删除的唯一（应用层校验），业务按它读取模板
     */
    private String code;
    /**
     * 模板名称
     */
    private String name;
    /**
     * 模板内容 JSON：paper 为纸张宽高（毫米），template 为 HiPrint 的模板 JSON
     *
     * 保存前经 {@link AjPrintContentValidator} 校验
     */
    private String content;
    /**
     * 版本号，乐观锁
     */
    @Version
    private Integer version;
    /**
     * 备注
     */
    private String remark;

}

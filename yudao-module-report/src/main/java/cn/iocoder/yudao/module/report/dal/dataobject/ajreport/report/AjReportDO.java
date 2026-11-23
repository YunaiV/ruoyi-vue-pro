package cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dashboard.AjDashboardDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel.AjExcelDO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.*;

/**
 * AJ 报表 DO
 *
 * 不带租户列，使用 {@link TenantIgnore}：AJ 报表只开放给一个租户（见 AjTenantScopeInterceptor），按编码全局引用
 * 编码唯一由应用层校验，不建数据库唯一索引；逻辑删除后同编码可以重新创建
 * 大屏 {@link AjDashboardDO}、Excel {@link AjExcelDO} 与报表一对一，内容按报表编码关联
 *
 * @author 芋道源码
 */
@TableName("report_aj_report")
@KeySequence("report_aj_report_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@TenantIgnore
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AjReportDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 报表编码，唯一，创建后不可修改
     */
    private String code;
    /**
     * 报表名称
     */
    private String name;
    /**
     * 报表分组
     */
    private String groupName;
    /**
     * 报表类型
     *
     * 枚举 {@link AjReportTypeEnum}
     */
    private String type;
    /**
     * 缩略图地址
     */
    private String picUrl;
    /**
     * 报表描述
     */
    private String description;
    /**
     * 报表作者
     */
    private String author;
    /**
     * 下载次数
     */
    private Long downloadCount;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}；关闭后分享链接不可访问
     */
    private Integer status;
    /**
     * 版本号，乐观锁
     */
    @Version
    private Integer version;

}

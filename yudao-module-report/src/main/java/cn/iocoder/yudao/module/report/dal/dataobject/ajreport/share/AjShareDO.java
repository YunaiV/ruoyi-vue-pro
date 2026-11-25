package cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.time.LocalDateTime;

/**
 * AJ 报表分享 DO
 *
 * 不带租户列，使用 {@link TenantIgnore}，与报表一致；删除为逻辑删除，删除即撤销分享
 * 没有状态列：是否可用只看是否删除、是否过期、报表是否开启；没有版本号：延期时锁定分享行后顺延
 * code 保留单列唯一索引（含已删除的行）：编码由系统随机生成且不复用，避免撤销的链接被新分享恢复
 *
 * @author 芋道源码
 */
@TableName("report_aj_share")
@KeySequence("report_aj_share_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@TenantIgnore
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AjShareDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 分享编码，唯一，系统生成
     */
    private String code;
    /**
     * 有效天数，0 表示永久
     */
    private Integer validDays;
    /**
     * 过期时间，永久分享为 2099-01-01
     */
    private LocalDateTime expireTime;
    /**
     * 访问令牌种子，随机生成，用于签发和校验匿名访问令牌
     */
    private String tokenSeed;
    /**
     * 分享链接：应用内路径 /report/aj/share-link/{分享编码}，不含域名和前端部署路径
     */
    private String url;
    /**
     * 访问密码，为空表示不需要密码
     */
    private String password;
    /**
     * 报表编码
     *
     * 关联 {@link AjReportDO#getCode()}
     */
    private String reportCode;
    /**
     * 报表类型，创建分享时取自报表目录写入，之后不变
     *
     * 枚举 {@link AjReportTypeEnum}；匿名访问要求当前同编码报表的类型与它相同，为空（升级前的旧分享）时不可访问
     */
    private String reportType;
    /**
     * 报表名称快照
     *
     * 冗余 {@link AjReportDO#getName()}，创建分享时写入，报表改名后不同步；用于管理列表按名称查询
     */
    private String reportName;

}

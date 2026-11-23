package cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dashboard;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.*;

/**
 * AJ 大屏 DO
 *
 * 与报表一对一，按报表编码关联；保存时锁定报表行，保证同一报表只有一条未删除的大屏，不建唯一索引
 * 没有状态列，是否可用以报表的状态为准；组件见 {@link AjDashboardWidgetDO}
 *
 * @author 芋道源码
 */
@TableName("report_aj_dashboard")
@KeySequence("report_aj_dashboard_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@TenantIgnore
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AjDashboardDO extends BaseDO {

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
     * 大屏标题
     */
    private String title;
    /**
     * 宽度，单位 px
     */
    private Integer width;
    /**
     * 高度，单位 px
     */
    private Integer height;
    /**
     * 背景色
     */
    private String backgroundColor;
    /**
     * 背景图片地址
     */
    private String backgroundImageUrl;
    /**
     * 设计器辅助线 JSON
     */
    private String presetLine;
    /**
     * 自动刷新间隔，单位秒；为空或 0 不刷新
     */
    private Integer refreshSeconds;
    /**
     * 版本号，乐观锁；组件随大屏整组替换，由这里的版本号一并保护
     */
    @Version
    private Integer version;

}

package cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dashboard;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/**
 * AJ 大屏组件 DO
 *
 * 独立子表：按报表编码归属大屏，随大屏整组替换（旧组件逻辑删除后重新插入）；
 * 没有状态、版本号，由 {@link AjDashboardDO#getVersion()} 保护；设计器里的组件编号在 setup JSON 里，不做唯一约束
 *
 * @author 芋道源码
 */
@TableName("report_aj_dashboard_widget")
@KeySequence("report_aj_dashboard_widget_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@TenantIgnore
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AjDashboardWidgetDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 报表编码
     *
     * 关联 {@link AjReportDO#getCode()}，即所属的 {@link AjDashboardDO#getReportCode()}
     */
    private String reportCode;
    /**
     * 组件类型，例如 widget-text、widget-barchart
     *
     * 取值由前端设计器注册的组件决定，保持开放字符串，不建后端枚举
     */
    private String type;
    /**
     * 渲染属性 JSON
     */
    private String setup;
    /**
     * 数据属性 JSON，含引用的数据集编码 setCode
     */
    private String data;
    /**
     * 折叠面板属性 JSON
     */
    private String collapse;
    /**
     * 大小位置属性 JSON
     */
    private String position;
    /**
     * 配置项 JSON
     */
    private String options;
    /**
     * 排序，即图层顺序，升序
     */
    private Integer sort;

}

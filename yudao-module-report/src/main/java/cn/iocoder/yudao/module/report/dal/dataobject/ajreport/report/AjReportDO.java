package cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.framework.mybatis.core.type.LongListTypeHandler;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportViewScopeEnum;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetDO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * AJ 报表 DO
 *
 * 一行承载一张报表（或一个打印模板）的基本信息与设计内容，类型见 {@link AjReportTypeEnum}。
 * 版本号由 AjReportMapper 用显式条件更新，不使用乐观锁插件（它在版本号为 null 时会跳过检查）。
 * 「同租户未删除的编码唯一」由数据库的生成列 active_code 加唯一索引保证，该列只给索引用，不进本类
 *
 * @author 芋道源码
 */
@TableName(value = "report_aj_report", autoResultMap = true)
@KeySequence("report_aj_report_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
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
     * 归属登记的数据集编码
     *
     * 每个编码关联 {@link AjDataSetDO#getCode()}；库里存为 JSON 字符串数组（数据集编码可以含逗号，逗号分隔会丢数据）。
     * null 和空数组都表示没有登记；打印模板至多 1 个
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> setCodes;
    /**
     * 数据集默认查询参数 JSON，格式 {数据集编码: {参数名: 参数值}}；大屏、打印模板为空
     */
    private String setParam;
    /**
     * 设计内容：Excel、Word、PDF 是各自的快照，大屏是 {dashboard, widgets}，打印模板是 {paper, template}；从未保存过时为 null
     *
     * 列表、元数据查询不读这一列，见 AjReportMapper
     */
    private String content;
    /**
     * 版本号：修改基本信息、保存设计内容都校验它并加一（同一张报表只有这一个版本号）；下载次数加一不动它
     */
    private Integer version;

    /**
     * 可见范围
     *
     * 枚举 {@link AjReportViewScopeEnum}
     */
    private Integer viewScope;
    /**
     * 指定可见的用户编号；库里存为逗号分隔的字符串
     */
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> viewUserIds;
    /**
     * 指定可见的角色编号；库里存为逗号分隔的字符串
     */
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> viewRoleIds;

}

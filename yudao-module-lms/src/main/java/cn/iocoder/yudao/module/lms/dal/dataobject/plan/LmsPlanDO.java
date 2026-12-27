package cn.iocoder.yudao.module.lms.dal.dataobject.plan;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.cert.LmsCertTemplateDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScopeTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanTrainModeEnum;
import cn.iocoder.yudao.module.lms.spi.LmsFinishRule;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * LMS 培训计划 DO
 *
 * @author 芋道源码
 */
@TableName(value = "lms_plan", autoResultMap = true)
@KeySequence("lms_plan_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsPlanDO extends TenantBaseDO {

    // TODO @AI：0 表示未分类，需要枚举起来么？

    /**
     * 计划编号
     */
    @TableId
    private Long id;
    /**
     * 计划名称
     */
    private String name;
    /**
     * 分类编号；0 表示未分类
     *
     * 关联 {@link LmsCategoryDO#getId()}
     */
    private Long categoryId;
    /**
     * 封面地址
     */
    private String coverUrl;
    /**
     * 简介
     */
    private String description;
    /**
     * 计划图文详情（富文本）
     */
    private String content;
    /**
     * 最新班务公告
     */
    private String notice;
    /**
     * 班务公告发布时间
     */
    private LocalDateTime noticeTime;
    /**
     * 培训方式
     *
     * 枚举 {@link LmsPlanTrainModeEnum}
     */
    private Integer trainMode;
    /**
     * 开始时间
     */
    private LocalDateTime startTime;
    /**
     * 结束时间
     */
    private LocalDateTime endTime;
    /**
     * 状态
     *
     * 枚举 {@link LmsPlanStatusEnum}
     */
    private Integer status;
    /**
     * 发布时间
     */
    private LocalDateTime publishTime;
    /**
     * 入班方式
     *
     * 枚举 {@link LmsPlanJoinModeEnum}
     */
    private Integer joinMode;
    /**
     * 报名截止时间；为空表示使用结束时间
     */
    private LocalDateTime enrollEndTime;
    /**
     * 名额上限；0 表示不限
     */
    private Integer maxCount;
    /**
     * 已占名额人数；不含已退班
     */
    private Integer enrolledCount;
    /**
     * 人群范围
     *
     * 枚举 {@link LmsPlanScopeTypeEnum}
     */
    private Integer scopeType;
    /**
     * 部门或岗位编号数组；包含子部门
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Long> scopeIds;
    /**
     * 是否新员工每日自动补入
     */
    private Boolean autoJoin;
    /**
     * 是否必修课按序解锁；选修课不阻塞
     */
    private Boolean enforceCourseOrder;
    /**
     * 参训承诺书正文
     */
    private String commitment;
    /**
     * 外部扩展结业规则数组；为空表示仅使用内置规则
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<LmsFinishRule> finishRule;
    /**
     * 结业证书模板编号；0 表示不发证
     *
     * 关联 {@link LmsCertTemplateDO#getId()}
     */
    private Long certificateTemplateId;
    /**
     * 结业证书有效天数，单位：天；0 表示永久有效
     */
    private Integer certificateValidDays;
    /**
     * 来源计划编号
     *
     * 关联 {@link LmsPlanDO#getId()}
     */
    private Long sourcePlanId;
    /**
     * 负责人用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long ownerUserId;
    /**
     * 归属部门编号
     *
     * 关联 DeptDO 的 id 字段
     */
    private Long deptId;

}

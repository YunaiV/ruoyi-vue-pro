package cn.iocoder.yudao.module.lms.dal.dataobject.plan;

import cn.iocoder.yudao.framework.mybatis.core.type.LongListTypeHandler;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateTemplateDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScopeTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanTrainModeEnum;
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

    /**
     * 计划名称的最大长度
     */
    public static final int NAME_MAX_LENGTH = 100;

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
     * 是否已发送开班前提醒
     */
    private Boolean remindSent;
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
     * 开班后是否允许延迟报名
     */
    private Boolean allowLateEnroll;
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
     * 人群范围编号数组；仅部门或岗位范围时非空，部门范围包含子部门
     *
     * 1. {@link LmsPlanScopeTypeEnum#DEPT} 时，关联 DeptDO 的 id 字段
     * 2. {@link LmsPlanScopeTypeEnum#POST} 时，关联 PostDO 的 id 字段
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Long> scopeIds;
    /**
     * 是否必修课按序解锁；选修课不阻塞
     */
    private Boolean enforceCourseOrder;
    /**
     * 结业证书模板编号；0 表示不发证
     *
     * 关联 {@link LmsCertificateTemplateDO#getId()}
     */
    private Long certificateTemplateId;
    /**
     * 结业证书有效天数，单位：天；0 表示永久有效
     */
    private Integer certificateValidDays;
    /**
     * 来源计划编号；0 表示不是复制的计划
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
     * 协作者/助教用户编号数组
     *
     * 关联 AdminUserDO 的 id 字段
     */
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> assistantUserIds;
    /**
     * 归属部门编号；取负责人的部门，负责人调岗后不变，用于历史统计
     *
     * 关联 DeptDO 的 id 字段
     */
    private Long deptId;

}

package cn.iocoder.yudao.module.lms.dal.dataobject.study;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.enums.study.LmsCreditBizTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * LMS 学分流水 DO
 *
 * @author 芋道源码
 */
@TableName("lms_credit_record")
@KeySequence("lms_credit_record_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsCreditRecordDO extends TenantBaseDO {

    /**
     * 学分流水编号
     */
    @TableId
    private Long id;
    /**
     * 获分用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 部门编号
     *
     * 关联 DeptDO 的 id 字段
     */
    private Long deptId;
    /**
     * 类型
     *
     * 枚举 {@link LmsCreditBizTypeEnum}
     */
    private Integer bizType;
    /**
     * 幂等键；唯一
     */
    private String bizKey;
    /**
     * 选课编号
     *
     * 关联 {@link LmsEnrollmentDO#getId()}
     */
    private Long enrollmentId;
    /**
     * 课程编号
     *
     * 关联 {@link LmsCourseDO#getId()}
     */
    private Long courseId;
    /**
     * 学分；冲正为负数
     */
    private BigDecimal credit;
    /**
     * 归属年度；冲正继承原流水年度
     */
    private Integer creditYear;
    // TODO DONE @AI：为什么不使用 createTime？；业务包含手工补录学分（createManualCreditRecord），保留 gainTime 区分业务获分时间与入账 createTime
    /**
     * 获得时间
     */
    private LocalDateTime gainTime;
    /**
     * 说明或冲正原因
     */
    private String remark;

}

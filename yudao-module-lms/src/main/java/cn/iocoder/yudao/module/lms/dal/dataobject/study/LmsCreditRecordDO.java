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
     * 幂等键格式 - 课程完课：COURSE:{课程编号}:{归属年度}
     */
    public static final String BIZ_KEY_COURSE_FORMAT = "COURSE:%d:%d";
    /**
     * 幂等键格式 - 人工调整：MANUAL:{随机串}
     */
    public static final String BIZ_KEY_MANUAL_FORMAT = "MANUAL:%s";
    /**
     * 备注的最大长度
     */
    public static final int REMARK_MAX_LENGTH = 255;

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
     * 获分时部门编号；用户调岗后不变，用于年度学分统计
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
     * 幂等键；同一用户下唯一
     *
     * 格式见 {@link #BIZ_KEY_COURSE_FORMAT}、{@link #BIZ_KEY_MANUAL_FORMAT}
     */
    private String bizKey;
    /**
     * 选课编号；0 表示人工调整
     *
     * 关联 {@link LmsEnrollmentDO#getId()}
     */
    private Long enrollmentId;
    /**
     * 课程编号；0 表示人工调整
     *
     * 关联 {@link LmsCourseDO#getId()}
     */
    private Long courseId;
    /**
     * 学分；人工扣减为负数
     */
    private BigDecimal credit;
    /**
     * 归属年度
     */
    private Integer creditYear;
    /**
     * 获得时间
     */
    private LocalDateTime gainTime;
    /**
     * 说明
     */
    private String remark;

}

package cn.iocoder.yudao.module.lms.dal.dataobject.cert;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.enums.cert.LmsCertTemplateTypeEnum;
import cn.iocoder.yudao.module.lms.enums.cert.LmsCertificateSourceTypeEnum;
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

/**
 * LMS 证书 DO
 *
 * @author 芋道源码
 */
@TableName(value = "lms_certificate", autoResultMap = true)
@KeySequence("lms_certificate_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsCertificateDO extends TenantBaseDO {

    /**
     * 临期天数
     */
    public static final int EXPIRING_DAYS = 30;
    /**
     * 复训换证来源证书编号 - 非复训换证
     */
    public static final Long RETRAIN_FROM_CERT_ID_NONE = 0L;
    /**
     * 撤销人编号 - 系统自动撤销
     */
    public static final Long REVOKE_USER_ID_SYSTEM = 0L;

    /**
     * 证书编号
     */
    @TableId
    private Long id;
    /**
     * 来源类型
     *
     * 枚举 {@link LmsCertificateSourceTypeEnum}
     */
    private Integer sourceType;
    /**
     * 来源编号
     *
     * 根据 {@link #sourceType} 不同，关联：
     * 1. {@link LmsCertificateSourceTypeEnum#COURSE}：{@link LmsEnrollmentDO#getId()}
     * 2. {@link LmsCertificateSourceTypeEnum#PLAN}：{@link LmsPlanUserDO#getId()}
     * 3. {@link LmsCertificateSourceTypeEnum#REISSUE}：{@link LmsCertificateDO#getId()}
     */
    private Long sourceId;
    /**
     * 复训换证来源证书编号；{@link #RETRAIN_FROM_CERT_ID_NONE} 表示非复训换证
     *
     * 关联 {@link LmsCertificateDO#getId()}
     */
    private Long retrainFromCertId;
    /**
     * 持证用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 发证时部门编号
     *
     * 关联 DeptDO 的 id 字段
     */
    private Long deptId;
    /**
     * 课程编号
     *
     * 关联 {@link LmsCourseDO#getId()}
     */
    private Long courseId;
    /**
     * 课程标题快照
     *
     * 冗余 {@link LmsCourseDO#getName()}
     */
    private String courseTitle;
    /**
     * 计划编号
     *
     * 关联 {@link LmsPlanDO#getId()}
     */
    private Long planId;
    /**
     * 计划标题快照
     *
     * 冗余 {@link LmsPlanDO#getName()}
     */
    private String planTitle;
    /**
     * 模板类型
     *
     * 枚举 {@link LmsCertTemplateTypeEnum}
     */
    private Integer templateType;
    /**
     * 发证时模板配置快照
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private TemplateSnapshot templateSnapshot;
    /**
     * 公开验真码；唯一
     */
    private String verifyCode;
    /**
     * 发证时间
     */
    private LocalDateTime issueTime;
    /**
     * 到期时间；为空表示永久有效
     */
    private LocalDateTime expireTime;
    /**
     * 是否已撤销
     */
    private Boolean revoked;
    /**
     * 撤销时间
     */
    private LocalDateTime revokeTime;
    /**
     * 撤销人用户编号；{@link #REVOKE_USER_ID_SYSTEM} 表示系统自动撤销
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long revokeUserId;
    /**
     * 撤销原因
     */
    private String revokeReason;

    /**
     * 模板配置快照
     */
    @Data
    public static class TemplateSnapshot {

        /**
         * 模板类型
         *
         * 枚举 {@link LmsCertTemplateTypeEnum}
         */
        private Integer type;
        /**
         * 证书主标题
         */
        private String title;
        /**
         * 正文文案
         */
        private String content;
        /**
         * 颁发机构名称
         */
        private String issuerName;
        /**
         * 底图地址
         */
        private String backgroundUrl;
        /**
         * Logo 地址
         */
        private String logoUrl;
        /**
         * 公章地址
         */
        private String sealUrl;
        /**
         * 签名地址
         */
        private String signatureUrl;
        /**
         * 签发人姓名及职务
         */
        private String signerName;

    }

}

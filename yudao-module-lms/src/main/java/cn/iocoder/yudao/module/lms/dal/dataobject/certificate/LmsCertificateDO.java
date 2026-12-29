package cn.iocoder.yudao.module.lms.dal.dataobject.certificate;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.enums.certificate.LmsCertificateSourceTypeEnum;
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
     * 验真码长度
     */
    public static final int VERIFY_CODE_LENGTH = 24;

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
     * 1. {@link LmsCertificateSourceTypeEnum#COURSE} 时，关联 {@link LmsEnrollmentDO#getId()}
     * 2. {@link LmsCertificateSourceTypeEnum#PLAN} 时，关联 {@link LmsPlanUserDO#getId()}
     */
    private Long sourceId;
    /**
     * 持证用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 发证时部门编号；持证人调岗后不变，用于历史统计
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
     * 课程标题；课程改名后不变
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
     * 计划标题；计划改名后不变
     *
     * 冗余 {@link LmsPlanDO#getName()}
     */
    private String planTitle;
    /**
     * 发证时的模板配置；模板修改后不变
     *
     * 冗余 {@link LmsCertificateTemplateDO} 的展示字段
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
     * 撤销人用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long revokeUserId;
    /**
     * 撤销原因
     */
    private String revokeReason;

    /**
     * 模板配置
     */
    @Data
    public static class TemplateSnapshot {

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

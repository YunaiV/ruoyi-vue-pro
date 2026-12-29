package cn.iocoder.yudao.module.exam.dal.dataobject.certificate;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.enums.certificate.ExamCertificateBackgroundEnum;
import cn.iocoder.yudao.module.exam.enums.certificate.ExamCertificateIssueTypeEnum;
import cn.iocoder.yudao.module.exam.enums.certificate.ExamCertificateStatusEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 电子证书 DO
 *
 * @author 芋道源码
 */
@TableName(value = "exam_certificate", autoResultMap = true)
@KeySequence("exam_certificate_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamCertificateDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 证书编号；唯一；格式：前缀 + yyyyMMdd + 6 位自增序号
     */
    private String certificateNo;
    /**
     * 证书模板编号
     *
     * 关联 {@link ExamCertificateTemplateDO#getId()}
     */
    private Long templateId;
    /**
     * 考试编号
     *
     * 关联 {@link ExamExaminationDO#getId()}
     */
    private Long examinationId;
    /**
     * 答卷编号
     *
     * 关联 {@link ExamAnswerDO#getId()}
     */
    private Long answerId;
    /**
     * 持证人用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 颁发时的持证人部门编号；保留原因：证书留档，不随调岗变化
     *
     * 冗余 AdminUserDO 的 deptId 字段
     */
    private Long deptId;
    /**
     * 颁发时的持证人姓名；保留原因：证书留档，不随改名变化
     *
     * 冗余 AdminUserDO 的 nickname 字段
     */
    private String userName;
    /**
     * 考试名称
     *
     * 冗余 {@link ExamExaminationDO#getName()}
     */
    private String examName;
    /**
     * 获证成绩
     *
     * 冗余 {@link ExamCandidateDO#getFinalScore()}
     */
    private BigDecimal finalScore;
    /**
     * 证书模板快照
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private TemplateSnapshot templateSnapshot;
    /**
     * 颁发方式
     *
     * 枚举 {@link ExamCertificateIssueTypeEnum}
     */
    private Integer issueType;
    /**
     * 颁发时间
     */
    private LocalDateTime issueTime;
    /**
     * 到期时间；NULL 表示永久有效
     */
    private LocalDateTime expireTime;
    /**
     * 证书状态
     *
     * 枚举 {@link ExamCertificateStatusEnum}
     */
    private Integer status;
    /**
     * 最近一次吊销原因
     */
    private String revokeReason;
    /**
     * 最近一次吊销时间
     */
    private LocalDateTime revokeTime;

    /**
     * 证书模板快照
     */
    @Data
    public static class TemplateSnapshot {

        /**
         * 发证机构名称
         */
        private String organizationName;
        /**
         * 底图标识
         *
         * 枚举 {@link ExamCertificateBackgroundEnum}
         */
        private String backgroundKey;
        /**
         * 印章图片地址
         */
        private String sealUrl;
        /**
         * 有效天数，单位：天；{@link ExamCertificateTemplateDO#VALID_DAYS_PERMANENT} 表示永久有效
         */
        private Integer validDays;

    }

}

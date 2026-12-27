package cn.iocoder.yudao.module.exam.dal.dataobject.certificate;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.enums.certificate.ExamCertificateBackgroundEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 电子证书模板 DO
 *
 * @author 芋道源码
 */
@TableName("exam_certificate_template")
@KeySequence("exam_certificate_template_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamCertificateTemplateDO extends TenantBaseDO {

    /**
     * 有效天数 - 永久有效
     */
    public static final Integer VALID_DAYS_PERMANENT = 0;

    /**
     * 模板编号
     */
    @TableId
    private Long id;
    /**
     * 模板名称
     */
    private String name;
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
     * 证书编号前缀；例如 SAFE2026
     */
    private String noPrefix;
    /**
     * 有效天数，单位：天；{@link #VALID_DAYS_PERMANENT} 表示永久有效
     */
    private Integer validDays;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}

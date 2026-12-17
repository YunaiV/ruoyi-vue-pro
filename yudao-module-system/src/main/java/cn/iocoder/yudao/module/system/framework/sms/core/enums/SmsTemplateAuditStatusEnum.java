package cn.iocoder.yudao.module.system.framework.sms.core.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 短信模板的审核状态枚举
 *
 * @author 芋道源码
 */
@AllArgsConstructor
@Getter
public enum SmsTemplateAuditStatusEnum {

    CHECKING(1), // 审核中
    SUCCESS(2), // 审核通过
    FAIL(3); // 审核不通过

    /**
     * 状态
     */
    private final Integer status;

}

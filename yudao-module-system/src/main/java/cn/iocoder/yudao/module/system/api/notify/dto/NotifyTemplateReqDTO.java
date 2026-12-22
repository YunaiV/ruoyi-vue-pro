package cn.iocoder.yudao.module.system.api.notify.dto;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import lombok.Data;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

@Data
public class NotifyTemplateReqDTO {

    /**
     * 模版名称
     */
    @NotEmpty(message = "模版名称不能为空")
    private String name;

    /**
     * 模版编码
     */
    @NotNull(message = "模版编码不能为空")
    private String code;

    /**
     * 模版类型
     *
     * 对应 system_notify_template_type 字典
     */
    @NotNull(message = "模版类型不能为空")
    private Integer type;

    /**
     * 发送人名称
     */
    @NotEmpty(message = "发送人名称不能为空")
    private String nickname;

    /**
     * 模版内容
     *
     * 内容的参数，使用 {} 包括，例如说 {name}
     */
    @NotEmpty(message = "模版内容不能为空")
    private String content;

    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    @NotNull(message = "状态不能为空")
    @InEnum(value = CommonStatusEnum.class, message = "状态必须是 {value}")
    private Integer status;

    /**
     * 备注，可为空
     */
    private String remark;

}

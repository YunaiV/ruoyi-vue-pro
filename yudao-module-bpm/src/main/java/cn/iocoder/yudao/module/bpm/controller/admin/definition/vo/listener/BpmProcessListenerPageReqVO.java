package cn.iocoder.yudao.module.bpm.controller.admin.definition.vo.listener;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.bpm.enums.definition.BpmProcessListenerTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - BPM 流程监听器分页 Request VO")
@Data
public class BpmProcessListenerPageReqVO extends PageParam {

    @Schema(description = "监听器名字", example = "赵六")
    private String name;

    @Schema(description = "监听器类型，参见 BpmProcessListenerTypeEnum 枚举", example = "execution")
    @InEnum(BpmProcessListenerTypeEnum.class)
    private String type;

    @Schema(description = "监听事件", example = "start")
    private String event;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "1")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
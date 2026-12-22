package cn.iocoder.yudao.module.mes.controller.admin.pro.andon.vo.config;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProAndonLevelEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - MES 安灯呼叫配置分页 Request VO")
@Data
public class MesProAndonConfigPageReqVO extends PageParam {

    @Schema(description = "呼叫原因", example = "设备故障")
    private String reason;

    @Schema(description = "级别，参见 MesProAndonLevelEnum 枚举", example = "1")
    @InEnum(MesProAndonLevelEnum.class)
    private Integer level;

}

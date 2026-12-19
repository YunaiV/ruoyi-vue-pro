package cn.iocoder.yudao.module.mes.controller.admin.qc.rqc.vo.line;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

<<<<<<< HEAD
import javax.validation.constraints.NotNull;

@Schema(description = "管理后台 - MES 退货检验行分页 Request VO")
=======
@Schema(description = "管理后台 - MES 退货检验单行分页 Request VO")
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
@Data
public class MesQcRqcLinePageReqVO extends PageParam {

    @Schema(description = "退货检验单 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    @NotNull(message = "退货检验单 ID 不能为空")
    private Long rqcId;

}

package cn.iocoder.yudao.module.promotion.controller.admin.diy.vo.page;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

<<<<<<< HEAD:yudao-module-mall/yudao-module-promotion/src/main/java/cn/iocoder/yudao/module/promotion/controller/admin/diy/vo/page/DiyPageBaseVO.java
import javax.validation.constraints.NotNull;
=======
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937:yudao-module-mall/yudao-module-promotion/src/main/java/cn/iocoder/yudao/module/promotion/controller/admin/diy/vo/page/DiyPageSaveReqVO.java
import java.util.List;

@Schema(description = "管理后台 - 装修页面创建/修改 Request VO")
@Data
public class DiyPageSaveReqVO {

    @Schema(description = "装修页面编号", example = "12082")
    private Long id;

    @Schema(description = "装修模板编号", example = "26179")
    private Long templateId;

    @Schema(description = "页面名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "首页")
    @NotNull(message = "页面名称不能为空")
    private String name;

    @Schema(description = "备注", example = "随便")
    private String remark;

    @Schema(description = "预览图")
    private List<String> previewPicUrls;

}

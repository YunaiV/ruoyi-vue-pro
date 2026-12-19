package cn.iocoder.yudao.module.promotion.controller.admin.diy.vo.template;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

<<<<<<< HEAD:yudao-module-mall/yudao-module-promotion/src/main/java/cn/iocoder/yudao/module/promotion/controller/admin/diy/vo/template/DiyTemplateBaseVO.java
import javax.validation.constraints.NotEmpty;
=======
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937:yudao-module-mall/yudao-module-promotion/src/main/java/cn/iocoder/yudao/module/promotion/controller/admin/diy/vo/template/DiyTemplateSaveReqVO.java
import java.util.List;

@Schema(description = "管理后台 - 装修模板创建/修改 Request VO")
@Data
public class DiyTemplateSaveReqVO {

    @Schema(description = "装修模板编号", example = "31209")
    private Long id;

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "默认主题")
    @NotEmpty(message = "模板名称不能为空")
    private String name;

    @Schema(description = "备注", example = "默认主题")
    private String remark;

    @Schema(description = "预览图", example = "[https://www.iocoder.cn/1.jpg]")
    private List<String> previewPicUrls;

}

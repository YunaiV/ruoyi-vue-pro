package cn.iocoder.yudao.module.member.controller.admin.tag.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

<<<<<<< HEAD:yudao-module-member/src/main/java/cn/iocoder/yudao/module/member/controller/admin/tag/vo/MemberTagBaseVO.java
import javax.validation.constraints.NotNull;

/**
 * 会员标签 Base VO，提供给添加、修改、详细的子 VO 使用
 * 如果子 VO 存在差异的字段，请不要添加到这里，影响 Swagger 文档生成
 */
=======
@Schema(description = "管理后台 - 会员标签创建/修改 Request VO")
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937:yudao-module-member/src/main/java/cn/iocoder/yudao/module/member/controller/admin/tag/vo/MemberTagSaveReqVO.java
@Data
public class MemberTagSaveReqVO {

    @Schema(description = "编号，修改时必传", example = "907")
    private Long id;

    @Schema(description = "标签名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "李四")
    @NotNull(message = "标签名称不能为空")
    private String name;

}

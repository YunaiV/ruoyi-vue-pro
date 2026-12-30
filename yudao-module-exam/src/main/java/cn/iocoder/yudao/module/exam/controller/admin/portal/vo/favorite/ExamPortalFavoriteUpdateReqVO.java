package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.favorite;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.enums.favorite.ExamFavoriteBizTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 考试中心的更新收藏 Request VO")
@Data
public class ExamPortalFavoriteUpdateReqVO {

    @Schema(description = "业务类型，参见 ExamFavoriteBizTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "业务类型不能为空")
    @InEnum(ExamFavoriteBizTypeEnum.class)
    private Integer bizType;

    @Schema(description = "业务编号，即考试编号或题库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "业务编号不能为空")
    private Long bizId;

    @Schema(description = "是否收藏", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "是否收藏不能为空")
    private Boolean favorite;

}

package cn.iocoder.yudao.module.promotion.controller.app.reward.vo;

import cn.iocoder.yudao.module.promotion.controller.admin.reward.vo.RewardActivityRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "用户 App - 满减送活动 Response VO")
@Data
public class AppRewardActivityRespVO {

    @Schema(description = "活动编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Integer id;

    @Schema(description = "活动状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "活动标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "满啦满啦")
    private String name;

    @Schema(description = "开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime startTime;

    @Schema(description = "结束时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime endTime;

    @Schema(description = "条件类型，参见 PromotionConditionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer conditionType;

    @Schema(description = "商品范围，参见 PromotionProductScopeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer productScope;

    @Schema(description = "商品 SPU 编号的数组", example = "1,2,3")
    private List<Long> productScopeValues;

    @Schema(description = "优惠规则的数组")
    private List<Rule> rules;

    @Schema(description = "优惠规则")
    @Data
    public static class Rule extends RewardActivityRespVO.Rule {

        @Schema(description = "规则描述", example = "满 1.00 元减 1.00、包邮、送 100 积分")
        private String description; // 通过 {@link #limit}、{@link #discountPrice} 等字段进行拼接

    }

}

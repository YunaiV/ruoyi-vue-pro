package cn.iocoder.yudao.module.trade.controller.app.aftersale.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Set;

@Schema(description = "用户 App - 交易售后分页 Request VO")
@Data
public class AppAfterSalePageReqVO extends PageParam {

    @Schema(description = "售后状态", example = "10, 20")
    private Set<Integer> statuses;

}

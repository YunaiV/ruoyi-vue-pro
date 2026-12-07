package cn.iocoder.yudao.module.promotion.controller.admin.seckill.vo.activity;


import cn.iocoder.yudao.module.promotion.controller.admin.seckill.vo.product.SeckillProductBaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 秒杀活动创建 Request VO")
@Data
public class SeckillActivityCreateReqVO extends SeckillActivityBaseVO {

    @Schema(description = "秒杀商品", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<SeckillProductBaseVO> products;

}

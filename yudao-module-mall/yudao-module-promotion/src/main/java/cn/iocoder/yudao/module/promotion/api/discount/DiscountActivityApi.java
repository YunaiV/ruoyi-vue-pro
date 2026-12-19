package cn.iocoder.yudao.module.promotion.api.discount;

import cn.iocoder.yudao.module.promotion.api.discount.dto.DiscountProductRespDTO;

import java.util.Collection;
import java.util.List;

/**
 * 限时折扣 API 接口
 *
 * @author 芋道源码
 */
public interface DiscountActivityApi {

    /**
     * 查询指定 SKU 匹配的限时折扣商品列表
     *
     * @param skuIds 商品 SKU 编号数组
     * @return 限时折扣商品列表
     */
    List<DiscountProductRespDTO> getMatchDiscountProductListBySkuIds(Collection<Long> skuIds);

}

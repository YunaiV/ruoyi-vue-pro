package cn.iocoder.yudao.module.promotion.api.bargain;

/**
 * 砍价活动 API 接口
 *
 * @author HUIHUI
 */
public interface BargainActivityApi {

    /**
     * 更新砍价活动库存
     *
     * @param id 砍价活动编号
     * @param count 库存变化数量，负数为扣减，正数为恢复
     */
    void updateBargainActivityStock(Long id, Integer count);

}

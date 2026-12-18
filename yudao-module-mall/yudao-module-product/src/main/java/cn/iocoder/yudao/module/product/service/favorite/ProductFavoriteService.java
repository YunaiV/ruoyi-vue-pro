package cn.iocoder.yudao.module.product.service.favorite;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.product.controller.admin.favorite.vo.ProductFavoritePageReqVO;
import cn.iocoder.yudao.module.product.controller.app.favorite.vo.AppFavoritePageReqVO;
import cn.iocoder.yudao.module.product.dal.dataobject.favorite.ProductFavoriteDO;

import jakarta.validation.Valid;

/**
 * 商品收藏 Service 接口
 *
 * @author jason
 */
public interface ProductFavoriteService {

    /**
     * 新增商品收藏
     *
     * @param userId 用户编号
     * @param spuId  SPU 编号
     * @return 收藏编号
     */
    Long createFavorite(Long userId, Long spuId);

    /**
     * 取消商品收藏
     *
     * @param userId 用户编号
     * @param spuId SPU 编号
     */
    void deleteFavorite(Long userId, Long spuId);

    /**
     * 查询用户的商品收藏分页
     *
     * @param userId    用户编号
     * @param pageReqVO 分页查询
     * @return 商品收藏分页
     */
    PageResult<ProductFavoriteDO> getFavoritePage(Long userId, @Valid AppFavoritePageReqVO pageReqVO);

    /**
     * 查询商品收藏分页
     *
     * @param pageReqVO 分页查询
     * @return 商品收藏分页
     */
    PageResult<ProductFavoriteDO> getFavoritePage(@Valid ProductFavoritePageReqVO pageReqVO);

    /**
     * 查询用户对指定商品的收藏
     *
     * @param userId 用户编号
     * @param spuId  SPU 编号
     * @return 商品收藏，未收藏时为 null
     */
    ProductFavoriteDO getFavorite(Long userId, Long spuId);

    /**
     * 查询用户的商品收藏数量
     *
     * @param userId 用户编号
     * @return 商品收藏数量
     */
    Long getFavoriteCount(Long userId);

}

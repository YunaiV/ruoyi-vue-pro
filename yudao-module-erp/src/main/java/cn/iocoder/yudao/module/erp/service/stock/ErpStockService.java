package cn.iocoder.yudao.module.erp.service.stock;

import cn.hutool.core.lang.Pair;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.stock.ErpStockPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;

/**
 * ERP 产品库存 Service 接口
 *
 * @author 芋道源码
 */
public interface ErpStockService {

    /**
     * 查询产品库存
     *
     * @param id 编号
     * @return 库存
     */
    ErpStockDO getStock(Long id);

    /**
     * 查询指定产品和仓库的产品库存
     *
     * @param productId 产品编号
     * @param warehouseId 仓库编号
     * @return 产品库存
     */
    ErpStockDO getStock(Long productId, Long warehouseId);

    /**
     * 查询产品库存数量
     *
     * 如果不存在库存记录，则返回 0
     *
     * @param productId 产品编号
     * @return 产品库存数量
     */
    BigDecimal getStockCount(Long productId);

    /**
     * 查询指定「产品 + 仓库」组合的产品库存 Map
     *
     * 如果同一组合存在多条库存记录，则抛出异常，和 {@link #getStock(Long, Long)} 一致
     *
     * @param productWarehouseIds 「产品编号, 仓库编号」数组
     * @return 产品库存 Map，key 为「产品编号, 仓库编号」。没有库存记录的不返回
     */
    Map<Pair<Long, Long>, ErpStockDO> getStockMap(Collection<Pair<Long, Long>> productWarehouseIds);

    /**
     * 查询指定产品在全部仓库的库存数量 Map
     *
     * @param productIds 产品编号数组
     * @return 产品库存数量 Map，key 为产品编号。没有库存记录的不返回
     */
    Map<Long, BigDecimal> getStockCountMap(Collection<Long> productIds);

    /**
     * 查询产品库存分页
     *
     * @param pageReqVO 分页查询
     * @return 库存分页
     */
    PageResult<ErpStockDO> getStockPage(ErpStockPageReqVO pageReqVO);

    /**
     * 增量更新产品库存数量
     *
     * @param productId 产品编号
     * @param warehouseId 仓库编号
     * @param count 增量数量：正数，表示增加；负数，表示减少
     * @return 更新后的库存
     */
    BigDecimal updateStockCountIncr(Long productId, Long warehouseId, BigDecimal count);

}
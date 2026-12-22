package cn.iocoder.yudao.module.erp.dal.mysql.stock;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.stock.ErpStockPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * ERP 产品库存 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ErpStockMapper extends BaseMapperX<ErpStockDO> {

    default PageResult<ErpStockDO> selectPage(ErpStockPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpStockDO>()
                .eqIfPresent(ErpStockDO::getProductId, reqVO.getProductId())
                .eqIfPresent(ErpStockDO::getWarehouseId, reqVO.getWarehouseId())
                .orderByDesc(ErpStockDO::getId));
    }

    default ErpStockDO selectByProductIdAndWarehouseId(Long productId, Long warehouseId) {
        return selectOne(ErpStockDO::getProductId, productId,
                ErpStockDO::getWarehouseId, warehouseId);
    }

    default List<ErpStockDO> selectListByProductIdsAndWarehouseIds(Collection<Long> productIds, Collection<Long> warehouseIds) {
        return selectList(new LambdaQueryWrapperX<ErpStockDO>()
                .in(ErpStockDO::getProductId, productIds)
                .in(ErpStockDO::getWarehouseId, warehouseIds));
    }

    /**
     * 原子增减库存数量
     *
     * @param id 库存编号
     * @param count 增减数量：正数表示增加，负数表示减少
     * @param negativeEnable 是否允许扣减为负数；不允许时，只有现有库存不小于扣减数量才会更新
     * @return 影响行数，0 表示库存不足或记录不存在
     */
    default int updateCountIncr(Long id, BigDecimal count, boolean negativeEnable) {
        LambdaUpdateWrapper<ErpStockDO> updateWrapper = new LambdaUpdateWrapper<ErpStockDO>()
                .eq(ErpStockDO::getId, id);
        if (count.compareTo(BigDecimal.ZERO) > 0) {
            updateWrapper.setIncrBy(ErpStockDO::getCount, count);
        } else if (count.compareTo(BigDecimal.ZERO) < 0) {
            if (!negativeEnable) {
                updateWrapper.ge(ErpStockDO::getCount, count.abs());
            }
            updateWrapper.setDecrBy(ErpStockDO::getCount, count.abs());
        }
        return update(null, updateWrapper);
    }

    /**
     * 查询产品在全部仓库的库存数量之和
     *
     * @param productId 产品编号
     * @return 库存数量之和，没有库存记录时为 0
     */
    default BigDecimal selectSumByProductId(Long productId) {
        // SQL sum 查询
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ErpStockDO>()
                .select("SUM(count) AS sum_count")
                .eq("product_id", productId));
        // 获得数量
        if (CollUtil.isEmpty(result)) {
            return BigDecimal.ZERO;
        }
        return MapUtils.getBigDecimal(result.get(0), "sum_count", BigDecimal.ZERO);
    }

    /**
     * 基于产品编号数组，查询每个产品在全部仓库的库存数量之和
     *
     * @param productIds 产品编号数组
     * @return key：产品编号；value：库存数量之和。没有库存记录的产品不返回
     */
    default Map<Long, BigDecimal> selectCountSumMapByProductIds(Collection<Long> productIds) {
        // SQL sum 查询
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ErpStockDO>()
                .select("product_id, SUM(count) AS sum_count")
                .groupBy("product_id")
                .in("product_id", productIds));
        // 获得数量
        return convertMap(result, obj -> MapUtil.getLong(obj, "product_id"),
                obj -> MapUtils.getBigDecimal(obj, "sum_count", BigDecimal.ZERO));
    }

}
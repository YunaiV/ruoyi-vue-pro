package cn.iocoder.yudao.module.erp.service.common;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpImportRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpProductItemImportRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpProductItemImportVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpProductRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderItemImportExcelVO;
import cn.iocoder.yudao.module.erp.controller.admin.sale.vo.order.ErpSaleOrderItemImportExcelVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.check.ErpStockCheckItemImportExcelVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.in.ErpStockInItemImportExcelVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.move.ErpStockMoveItemImportExcelVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.out.ErpStockOutItemImportExcelVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import javax.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.ERP_IMPORT_LIST_IS_EMPTY;

/**
 * ERP 单据产品明细导入 Service 实现
 *
 * 通用解析逻辑按 {@link ErpProductItemImportVO} 契约处理，
 * 订单 / 出入库 / 调拨 / 盘点的差异由明细 VO 的实际类型判断。
 */
@Service
@Validated
public class ErpProductItemImportServiceImpl implements ErpProductItemImportService {

    @Resource
    private ErpProductService productService;
    @Resource
    private ErpStockService stockService;
    @Resource
    private ErpWarehouseService warehouseService;

    @Override
    public ErpImportRespVO importProductItemList(List<? extends ErpProductItemImportVO> items) {
        // 1. 参数校验
        if (CollUtil.isEmpty(items)) {
            throw exception(ERP_IMPORT_LIST_IS_EMPTY);
        }

        // 2. 批量查询产品（按条码）、仓库（按名称），避免逐行查库
        Set<String> productBarCodes = new HashSet<>();
        Set<String> warehouseNames = new HashSet<>();
        items.forEach(item -> {
            if (StrUtil.isNotBlank(item.getProductBarCode())) {
                productBarCodes.add(item.getProductBarCode());
            }
            if (StrUtil.isNotBlank(item.getWarehouseName())) {
                warehouseNames.add(item.getWarehouseName().trim());
            }
            if (StrUtil.isNotBlank(item.getFromWarehouseName())) {
                warehouseNames.add(item.getFromWarehouseName().trim());
            }
            if (StrUtil.isNotBlank(item.getToWarehouseName())) {
                warehouseNames.add(item.getToWarehouseName().trim());
            }
        });
        // 按条码分组，保留同条码的全部产品，用于识别重复
        Map<String, List<ErpProductRespVO>> productsByBarCode = convertMultiMap(
                productService.getProductVOListByBarCodes(productBarCodes), ErpProductRespVO::getBarCode);
        Map<String, ErpWarehouseDO> warehouseByName = warehouseService.getWarehouseMapByNames(warehouseNames);

        // 3. 逐行解析
        ErpImportRespVO respVO = ErpImportRespVO.builder()
                .createNames(new ArrayList<>()).updateNames(new ArrayList<>())
                .failureNames(new LinkedHashMap<>()).rows(new ArrayList<>()).build();
        Set<Long> productIds = new HashSet<>();
        Set<Pair<Long, Long>> productWarehouseIds = new HashSet<>();
        for (int i = 0; i < items.size(); i++) {
            ErpProductItemImportVO item = items.get(i);
            // 3.1 按明细 VO 类型识别单据场景
            boolean taxMode = item instanceof ErpPurchaseOrderItemImportExcelVO
                    || item instanceof ErpSaleOrderItemImportExcelVO;
            boolean checkMode = item instanceof ErpStockCheckItemImportExcelVO;
            boolean moveMode = item instanceof ErpStockMoveItemImportExcelVO;
            boolean singleWarehouse = item instanceof ErpStockInItemImportExcelVO
                    || item instanceof ErpStockOutItemImportExcelVO || checkMode;
            boolean hasWarehouse = singleWarehouse || moveMode;

            String barCode = item.getProductBarCode();
            String key = StrUtil.isNotBlank(barCode) ? barCode : "第" + (i + 1) + "行";
            // 同条码行追加行号，避免覆盖前面的失败信息
            if (respVO.getFailureNames().containsKey(key)) {
                key += "（第" + (i + 1) + "行）";
            }
            // 3.2 校验必填条码并解析产品
            if (StrUtil.isBlank(barCode)) {
                respVO.getFailureNames().put(key, "产品条码不能为空");
                continue;
            }
            List<ErpProductRespVO> products = productsByBarCode.get(barCode);
            if (CollUtil.isEmpty(products)) {
                respVO.getFailureNames().put(key, "产品条码[" + barCode + "]不存在");
                continue;
            }
            if (products.size() > 1) {
                respVO.getFailureNames().put(key, "产品条码[" + barCode + "]存在多个产品，请先处理重复条码");
                continue;
            }
            ErpProductRespVO product = products.get(0);
            // 3.3 解析仓库
            Long warehouseId = null;
            Long fromWarehouseId = null;
            Long toWarehouseId = null;
            if (singleWarehouse) {
                ErpWarehouseDO warehouse = warehouseByName.get(
                        StrUtil.trimToEmpty(item.getWarehouseName()));
                if (warehouse == null) {
                    respVO.getFailureNames().put(key, "仓库不存在");
                    continue;
                }
                warehouseId = warehouse.getId();
            } else if (moveMode) {
                ErpWarehouseDO fromWarehouse = warehouseByName.get(
                        StrUtil.trimToEmpty(item.getFromWarehouseName()));
                ErpWarehouseDO toWarehouse = warehouseByName.get(
                        StrUtil.trimToEmpty(item.getToWarehouseName()));
                if (fromWarehouse == null || toWarehouse == null) {
                    respVO.getFailureNames().put(key, "调出/调入仓库不存在");
                    continue;
                }
                fromWarehouseId = fromWarehouse.getId();
                toWarehouseId = toWarehouse.getId();
            }
            // 3.4 校验数量。盘点单的盈亏数量在批量查询账面库存后计算
            BigDecimal count = item.getCount();
            if (checkMode && item.getActualCount() == null) {
                respVO.getFailureNames().put(key, "实际库存不能为空");
                continue;
            }
            if (!checkMode && count == null) {
                respVO.getFailureNames().put(key, "数量不能为空");
                continue;
            }
            // 3.5 只收集校验通过的行，调拨单取调出仓库
            if (hasWarehouse) {
                productWarehouseIds.add(Pair.of(product.getId(), moveMode ? fromWarehouseId : warehouseId));
            } else {
                productIds.add(product.getId());
            }
            // 3.6 组装回填行
            BigDecimal price = item.getProductPrice() != null
                    ? item.getProductPrice() : product.getPurchasePrice();
            BigDecimal totalProductPrice = price != null && count != null
                    ? price.multiply(count) : null;
            BigDecimal taxPrice = taxMode && totalProductPrice != null && item.getTaxPercent() != null
                    ? totalProductPrice.multiply(item.getTaxPercent())
                            .divide(BigDecimal.valueOf(100)) : null;
            ErpProductItemImportRespVO row = ErpProductItemImportRespVO.builder()
                    .productId(product.getId())
                    .productUnitId(product.getUnitId())
                    .productUnitName(product.getUnitName())
                    .productBarCode(product.getBarCode())
                    .productPrice(price)
                    .count(count)
                    .actualCount(item.getActualCount())
                    .remark(item.getRemark())
                    .warehouseId(warehouseId)
                    .warehouseName(item.getWarehouseName())
                    .fromWarehouseId(fromWarehouseId)
                    .fromWarehouseName(item.getFromWarehouseName())
                    .toWarehouseId(toWarehouseId)
                    .toWarehouseName(item.getToWarehouseName())
                    .taxPercent(taxMode ? item.getTaxPercent() : null)
                    .totalProductPrice(taxMode ? totalProductPrice : null)
                    .taxPrice(taxPrice)
                    .totalPrice(totalProductPrice != null
                            ? totalProductPrice.add(taxPrice == null ? BigDecimal.ZERO : taxPrice) : null)
                    .build();
            respVO.getRows().add(row);
            respVO.getCreateNames().add(barCode);
        }
        // 4. 批量查询账面库存，按原顺序回填明细
        Map<Long, BigDecimal> stockCountMap = productIds.isEmpty()
                ? Collections.emptyMap() : stockService.getStockCountMap(productIds);
        Map<Pair<Long, Long>, ErpStockDO> stockMap = productWarehouseIds.isEmpty()
                ? Collections.emptyMap() : stockService.getStockMap(productWarehouseIds);

        for (ErpProductItemImportRespVO row : respVO.getRows()) {
            Long warehouseId = row.getFromWarehouseId() != null ? row.getFromWarehouseId() : row.getWarehouseId();
            if (warehouseId == null) {
                row.setStockCount(stockCountMap.getOrDefault(row.getProductId(), BigDecimal.ZERO));
                continue;
            }
            ErpStockDO stock = stockMap.get(Pair.of(row.getProductId(), warehouseId));
            row.setStockCount(stock != null ? stock.getCount() : BigDecimal.ZERO);
            // 只有盘点单填写实际库存，盈亏数量和金额依赖账面库存
            if (row.getActualCount() != null) {
                row.setCount(row.getActualCount().subtract(row.getStockCount()));
                if (row.getProductPrice() != null) {
                    row.setTotalPrice(row.getProductPrice().multiply(row.getCount()));
                }
            }
        }
        return respVO;
    }

}

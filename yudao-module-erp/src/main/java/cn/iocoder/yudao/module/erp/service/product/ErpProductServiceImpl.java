package cn.iocoder.yudao.module.erp.service.product;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpImportRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpProductImportExcelVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpProductPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpProductRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ProductSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductCategoryDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductUnitDO;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductMapper;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseInService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseOrderService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseReturnService;
import cn.iocoder.yudao.module.erp.service.sale.ErpSaleOrderService;
import cn.iocoder.yudao.module.erp.service.sale.ErpSaleOutService;
import cn.iocoder.yudao.module.erp.service.sale.ErpSaleReturnService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockCheckService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockInService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockOutService;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;

/**
 * ERP 产品 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ErpProductServiceImpl implements ErpProductService {

    @Resource
    private ErpProductMapper productMapper;

    @Resource
    private ErpProductCategoryService productCategoryService;
    @Resource
    private ErpProductUnitService productUnitService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ErpPurchaseOrderService purchaseOrderService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ErpPurchaseInService purchaseInService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ErpPurchaseReturnService purchaseReturnService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ErpSaleOrderService saleOrderService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ErpSaleOutService saleOutService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ErpSaleReturnService saleReturnService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ErpStockInService stockInService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ErpStockOutService stockOutService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ErpStockCheckService stockCheckService;

    @Override
    public Long createProduct(ProductSaveReqVO createReqVO) {
        // 校验分类、单位存在且启用
        validateProductCategoryAndUnit(productCategoryService.getProductCategory(createReqVO.getCategoryId()),
                productUnitService.getProductUnit(createReqVO.getUnitId()));
        // 校验条码非空且唯一
        validateProductBarCode(null, createReqVO.getBarCode());
        // 插入
        ErpProductDO product = BeanUtils.toBean(createReqVO, ErpProductDO.class);
        productMapper.insert(product);
        // 返回
        return product.getId();
    }

    @Override
    public void updateProduct(ProductSaveReqVO updateReqVO) {
        // 校验存在
        validateProductExists(updateReqVO.getId());
        // 校验分类、单位存在且启用
        validateProductCategoryAndUnit(productCategoryService.getProductCategory(updateReqVO.getCategoryId()),
                productUnitService.getProductUnit(updateReqVO.getUnitId()));
        // 校验条码非空且唯一
        validateProductBarCode(updateReqVO.getId(), updateReqVO.getBarCode());
        // 更新
        ErpProductDO updateObj = BeanUtils.toBean(updateReqVO, ErpProductDO.class);
        productMapper.updateById(updateObj);
    }

    @Override
    public void deleteProduct(Long id) {
        // 校验存在
        validateProductExists(id);
        // 校验未被任何业务单据明细引用，避免删除后产生悬空引用
        if (purchaseOrderService.getPurchaseOrderItemCountByProductId(id) > 0) {
            throw exception(PRODUCT_DELETE_FAIL_PURCHASE_ORDER_EXISTS);
        }
        if (purchaseInService.getPurchaseInItemCountByProductId(id) > 0) {
            throw exception(PRODUCT_DELETE_FAIL_PURCHASE_IN_EXISTS);
        }
        if (purchaseReturnService.getPurchaseReturnItemCountByProductId(id) > 0) {
            throw exception(PRODUCT_DELETE_FAIL_PURCHASE_RETURN_EXISTS);
        }
        if (saleOrderService.getSaleOrderItemCountByProductId(id) > 0) {
            throw exception(PRODUCT_DELETE_FAIL_SALE_ORDER_EXISTS);
        }
        if (saleOutService.getSaleOutItemCountByProductId(id) > 0) {
            throw exception(PRODUCT_DELETE_FAIL_SALE_OUT_EXISTS);
        }
        if (saleReturnService.getSaleReturnItemCountByProductId(id) > 0) {
            throw exception(PRODUCT_DELETE_FAIL_SALE_RETURN_EXISTS);
        }
        if (stockInService.getStockInItemCountByProductId(id) > 0) {
            throw exception(PRODUCT_DELETE_FAIL_STOCK_IN_EXISTS);
        }
        if (stockOutService.getStockOutItemCountByProductId(id) > 0) {
            throw exception(PRODUCT_DELETE_FAIL_STOCK_OUT_EXISTS);
        }
        if (stockCheckService.getStockCheckItemCountByProductId(id) > 0) {
            throw exception(PRODUCT_DELETE_FAIL_STOCK_CHECK_EXISTS);
        }
        // 删除
        productMapper.deleteById(id);
    }

    @Override
    public List<ErpProductDO> validateProductList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        List<ErpProductDO> list = productMapper.selectByIds(ids);
        Map<Long, ErpProductDO> productMap = convertMap(list, ErpProductDO::getId);
        for (Long id : ids) {
            ErpProductDO product = productMap.get(id);
            if (product == null) {
                throw exception(PRODUCT_NOT_EXISTS);
            }
            if (CommonStatusEnum.isDisable(product.getStatus())) {
                throw exception(PRODUCT_NOT_ENABLE, product.getName());
            }
        }
        return list;
    }

    /**
     * 校验产品存在
     *
     * @param id 编号
     */
    @VisibleForTesting
    void validateProductExists(Long id) {
        if (productMapper.selectById(id) == null) {
            throw exception(PRODUCT_NOT_EXISTS);
        }
    }

    /**
     * 校验产品分类、产品单位存在且启用
     *
     * @param category 产品分类
     * @param unit 产品单位
     */
    @VisibleForTesting
    void validateProductCategoryAndUnit(ErpProductCategoryDO category, ErpProductUnitDO unit) {
        if (category == null) {
            throw exception(PRODUCT_CATEGORY_NOT_EXISTS);
        }
        if (CommonStatusEnum.isDisable(category.getStatus())) {
            throw exception(PRODUCT_CATEGORY_NOT_ENABLE, category.getName());
        }
        if (unit == null) {
            throw exception(PRODUCT_UNIT_NOT_EXISTS);
        }
        if (CommonStatusEnum.isDisable(unit.getStatus())) {
            throw exception(PRODUCT_UNIT_NOT_ENABLE, unit.getName());
        }
    }

    /**
     * 校验产品条码非空且唯一，停用的产品也占用条码
     *
     * @param id 产品编号，新增时为空
     * @param barCode 产品条码
     */
    @VisibleForTesting
    void validateProductBarCode(Long id, String barCode) {
        if (StrUtil.isBlank(barCode)) {
            throw exception(PRODUCT_BAR_CODE_EMPTY);
        }
        ErpProductDO product = productMapper.selectByBarCode(barCode);
        if (product == null) {
            return;
        }
        if (ObjUtil.notEqual(product.getId(), id)) {
            throw exception(PRODUCT_BAR_CODE_DUPLICATE, barCode);
        }
    }

    @Override
    public ErpProductDO getProduct(Long id) {
        return productMapper.selectById(id);
    }

    @Override
    public List<ErpProductRespVO> getProductVOListByStatus(Integer status) {
        List<ErpProductDO> list = status == null ? productMapper.selectList() : productMapper.selectListByStatus(status);
        return buildProductVOList(list);
    }

    @Override
    public List<ErpProductRespVO> getProductVOList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        List<ErpProductDO> list = productMapper.selectByIds(ids);
        return buildProductVOList(list);
    }

    @Override
    public List<ErpProductRespVO> getProductVOListByBarCodes(Collection<String> barCodes) {
        if (CollUtil.isEmpty(barCodes)) {
            return Collections.emptyList();
        }
        List<ErpProductDO> list = productMapper.selectListByBarCodes(barCodes);
        return buildProductVOList(list);
    }

    @Override
    public PageResult<ErpProductRespVO> getProductVOPage(ErpProductPageReqVO pageReqVO) {
        PageResult<ErpProductDO> pageResult = productMapper.selectPage(pageReqVO);
        return new PageResult<>(buildProductVOList(pageResult.getList()), pageResult.getTotal());
    }

    /**
     * 拼装产品 VO 列表：批量查询产品分类、产品单位后，填充分类名、单位名
     */
    private List<ErpProductRespVO> buildProductVOList(List<ErpProductDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProductCategoryDO> categoryMap = productCategoryService.getProductCategoryMap(
                convertSet(list, ErpProductDO::getCategoryId));
        Map<Long, ErpProductUnitDO> unitMap = productUnitService.getProductUnitMap(
                convertSet(list, ErpProductDO::getUnitId));
        return BeanUtils.toBean(list, ErpProductRespVO.class, product -> {
            MapUtils.findAndThen(categoryMap, product.getCategoryId(),
                    category -> product.setCategoryName(category.getName()));
            MapUtils.findAndThen(unitMap, product.getUnitId(),
                    unit -> product.setUnitName(unit.getName()));
        });
    }

    @Override
    public Long getProductCountByCategoryId(Long categoryId) {
        return productMapper.selectCountByCategoryId(categoryId);
    }

    @Override
    public Long getProductCountByUnitId(Long unitId) {
        return productMapper.selectCountByUnitId(unitId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpImportRespVO importProductList(List<ErpProductImportExcelVO> importProducts, boolean updateSupport) {
        // 1. 参数校验
        if (CollUtil.isEmpty(importProducts)) {
            throw exception(ERP_IMPORT_LIST_IS_EMPTY);
        }

        // 2. 遍历，逐个创建或更新；单行失败不影响后续行（逐行等值查询，避免 IN 条件超过 1000 条）
        ErpImportRespVO respVO = ErpImportRespVO.builder()
                .createNames(new ArrayList<>()).updateNames(new ArrayList<>())
                .failureNames(new LinkedHashMap<>()).build();
        Map<String, Integer> barCodeRows = new HashMap<>(); // key：产品条码；value：首次出现的行号
        for (int i = 0; i < importProducts.size(); i++) {
            ErpProductImportExcelVO item = importProducts.get(i);
            String name = StrUtil.trimToEmpty(item.getName());
            String barCode = item.getBarCode();
            String key = StrUtil.isNotBlank(name) ? name : (StrUtil.isNotBlank(barCode) ? barCode : "第" + (i + 1) + "行");
            // 同名行追加行号，避免覆盖前面的失败信息
            if (respVO.getFailureNames().containsKey(key)) {
                key += "（第" + (i + 1) + "行）";
            }
            // 记录条码首次出现的行，该行导入失败时也占用条码
            Integer firstRow = StrUtil.isBlank(barCode) ? null : barCodeRows.putIfAbsent(barCode, i + 1);
            try {
                // 3.1 校验必填字段与关联数据
                if (StrUtil.isBlank(name)) {
                    respVO.getFailureNames().put(key, "产品名称不能为空");
                    continue;
                }
                if (StrUtil.isBlank(barCode)) {
                    respVO.getFailureNames().put(key, "产品条码不能为空");
                    continue;
                }
                if (firstRow != null) {
                    respVO.getFailureNames().put(key, "产品条码[" + barCode + "]与第" + firstRow + "行重复");
                    continue;
                }
                // 分类：编码优先（编码可唯一定位）；只有名称时可能匹配多条，需提示用户改填编码
                String categoryCode = StrUtil.trimToEmpty(item.getCategoryCode());
                String categoryName = StrUtil.trimToEmpty(item.getCategoryName());
                if (StrUtil.isBlank(categoryCode) && StrUtil.isBlank(categoryName)) {
                    respVO.getFailureNames().put(key, "产品分类编码、产品分类名称不能都为空");
                    continue;
                }
                ErpProductCategoryDO category;
                if (StrUtil.isNotBlank(categoryCode)) {
                    category = productCategoryService.getProductCategoryByCode(categoryCode);
                    if (category == null) {
                        respVO.getFailureNames().put(key, "产品分类编码[" + categoryCode + "]不存在");
                        continue;
                    }
                } else {
                    List<ErpProductCategoryDO> categories = productCategoryService.getProductCategoryListByName(categoryName);
                    if (CollUtil.isEmpty(categories)) {
                        respVO.getFailureNames().put(key, "产品分类名称[" + categoryName + "]不存在");
                        continue;
                    }
                    if (categories.size() > 1) {
                        respVO.getFailureNames().put(key, "产品分类名称[" + categoryName + "]存在多条，请填写产品分类编码");
                        continue;
                    }
                    category = categories.get(0);
                }
                String unitName = StrUtil.trimToEmpty(item.getUnitName());
                if (StrUtil.isBlank(unitName)) {
                    respVO.getFailureNames().put(key, "产品单位名称不能为空");
                    continue;
                }
                ErpProductUnitDO unit = productUnitService.getProductUnitByName(unitName);
                if (unit == null) {
                    respVO.getFailureNames().put(key, "产品单位名称[" + unitName + "]不存在");
                    continue;
                }
                validateProductCategoryAndUnit(category, unit);
                // 3.2 状态为空时默认启用
                if (item.getStatus() == null) {
                    item.setStatus(CommonStatusEnum.ENABLE.getStatus());
                }
                ProductSaveReqVO saveReqVO = BeanUtils.toBean(item, ProductSaveReqVO.class)
                        .setName(name)
                        .setCategoryId(category.getId())
                        .setUnitId(unit.getId());
                // 3.3 按产品条码判断创建 or 更新；分类、单位已校验，直接写入，避免重复查询
                List<ErpProductDO> existProducts = productMapper.selectListByBarCodes(Collections.singleton(barCode));
                if (existProducts.size() > 1) {
                    respVO.getFailureNames().put(key, "产品条码[" + barCode + "]存在多个产品，请先处理重复条码");
                    continue;
                }
                if (CollUtil.isNotEmpty(existProducts)) {
                    if (!updateSupport) {
                        respVO.getFailureNames().put(key, "产品条码已存在");
                        continue;
                    }
                    saveReqVO.setId(existProducts.get(0).getId());
                    productMapper.updateById(BeanUtils.toBean(saveReqVO, ErpProductDO.class));
                    respVO.getUpdateNames().add(name);
                } else {
                    productMapper.insert(BeanUtils.toBean(saveReqVO, ErpProductDO.class));
                    respVO.getCreateNames().add(name);
                }
            } catch (ServiceException ex) {
                respVO.getFailureNames().put(key, ex.getMessage());
            }
        }
        return respVO;
    }

}

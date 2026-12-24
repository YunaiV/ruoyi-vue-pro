package cn.iocoder.yudao.module.erp.service.product;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.unit.ErpProductUnitImportExcelVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.unit.ErpProductUnitPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.unit.ErpProductUnitSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpImportRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductUnitDO;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductUnitMapper;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;

/**
 * ERP 产品单位 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ErpProductUnitServiceImpl implements ErpProductUnitService {

    @Resource
    private ErpProductUnitMapper productUnitMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ErpProductService productService;

    @Override
    public Long createProductUnit(ErpProductUnitSaveReqVO createReqVO) {
        // 1. 校验名字唯一
        validateProductUnitNameUnique(null, createReqVO.getName());

        // 2. 插入
        ErpProductUnitDO unit = BeanUtils.toBean(createReqVO, ErpProductUnitDO.class);
        productUnitMapper.insert(unit);
        return unit.getId();
    }

    @Override
    public void updateProductUnit(ErpProductUnitSaveReqVO updateReqVO) {
        // 1.1 校验存在
        validateProductUnitExists(updateReqVO.getId());
        // 1.2 校验名字唯一
        validateProductUnitNameUnique(updateReqVO.getId(), updateReqVO.getName());
        // 2. 更新
        ErpProductUnitDO updateObj = BeanUtils.toBean(updateReqVO, ErpProductUnitDO.class);
        productUnitMapper.updateById(updateObj);
    }

    /**
     * 校验产品单位名称唯一
     *
     * @param id 产品单位编号，新增时为空
     * @param name 产品单位名称
     */
    @VisibleForTesting
    void validateProductUnitNameUnique(Long id, String name) {
        ErpProductUnitDO unit = productUnitMapper.selectByName(name);
        if (unit == null) {
            return;
        }
        // 如果 id 为空，说明不用比较是否为相同 id 的产品单位
        if (id == null) {
            throw exception(PRODUCT_UNIT_NAME_DUPLICATE);
        }
        if (ObjUtil.notEqual(unit.getId(), id)) {
            throw exception(PRODUCT_UNIT_NAME_DUPLICATE);
        }
    }

    @Override
    public void deleteProductUnit(Long id) {
        // 1.1 校验存在
        validateProductUnitExists(id);
        // 1.2 校验产品是否使用
        if (productService.getProductCountByUnitId(id) > 0) {
            throw exception(PRODUCT_UNIT_EXITS_PRODUCT);
        }
        // 2. 删除
        productUnitMapper.deleteById(id);
    }

    /**
     * 校验产品单位存在
     *
     * @param id 编号
     */
    @VisibleForTesting
    void validateProductUnitExists(Long id) {
        if (productUnitMapper.selectById(id) == null) {
            throw exception(PRODUCT_UNIT_NOT_EXISTS);
        }
    }

    @Override
    public ErpProductUnitDO getProductUnit(Long id) {
        return productUnitMapper.selectById(id);
    }

    @Override
    public PageResult<ErpProductUnitDO> getProductUnitPage(ErpProductUnitPageReqVO pageReqVO) {
        return productUnitMapper.selectPage(pageReqVO);
    }

    @Override
    public List<ErpProductUnitDO> getProductUnitListByStatus(Integer status) {
        return status == null ? productUnitMapper.selectList() : productUnitMapper.selectListByStatus(status);
    }

    @Override
    public List<ErpProductUnitDO> getProductUnitList(Collection<Long> ids) {
        return productUnitMapper.selectByIds(ids);
    }

    @Override
    public ErpProductUnitDO getProductUnitByName(String name) {
        return productUnitMapper.selectByName(name);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpImportRespVO importProductUnitList(List<ErpProductUnitImportExcelVO> importUnits, boolean updateSupport) {
        // 1. 参数校验
        if (CollUtil.isEmpty(importUnits)) {
            throw exception(ERP_IMPORT_LIST_IS_EMPTY);
        }

        // 2. 遍历，逐个创建或更新；单行失败不影响后续行（逐行等值查询，避免 IN 条件超过 1000 条）
        ErpImportRespVO respVO = ErpImportRespVO.builder()
                .createNames(new ArrayList<>()).updateNames(new ArrayList<>())
                .failureNames(new LinkedHashMap<>()).build();
        for (int i = 0; i < importUnits.size(); i++) {
            ErpProductUnitImportExcelVO item = importUnits.get(i);
            String name = StrUtil.trimToEmpty(item.getName());
            String key = StrUtil.isNotBlank(name) ? name : "第" + (i + 1) + "行";
            try {
                // 3.1 校验必填字段
                if (StrUtil.isBlank(name)) {
                    respVO.getFailureNames().put(key, "单位名称不能为空");
                    continue;
                }
                // 3.2 状态为空时默认启用
                if (item.getStatus() == null) {
                    item.setStatus(CommonStatusEnum.ENABLE.getStatus());
                }
                ErpProductUnitSaveReqVO saveReqVO = BeanUtils.toBean(item, ErpProductUnitSaveReqVO.class);
                saveReqVO.setName(name);
                // 3.3 判断创建 or 更新
                ErpProductUnitDO existUnit = productUnitMapper.selectByName(name);
                if (existUnit != null) {
                    if (!updateSupport) {
                        respVO.getFailureNames().put(key, "单位名称已存在");
                        continue;
                    }
                    saveReqVO.setId(existUnit.getId());
                    updateProductUnit(saveReqVO);
                    respVO.getUpdateNames().add(name);
                } else {
                    createProductUnit(saveReqVO);
                    respVO.getCreateNames().add(name);
                }
            } catch (ServiceException ex) {
                respVO.getFailureNames().put(key, ex.getMessage());
            }
        }
        return respVO;
    }

}

package cn.iocoder.yudao.module.erp.service.product;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.category.ErpProductCategoryImportExcelVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.category.ErpProductCategoryListReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.category.ErpProductCategorySaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpImportRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductCategoryDO;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductCategoryMapper;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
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
 * ERP 产品分类 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ErpProductCategoryServiceImpl implements ErpProductCategoryService {

    @Resource
    private ErpProductCategoryMapper erpProductCategoryMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ErpProductService productService;

    @Override
    public Long createProductCategory(ErpProductCategorySaveReqVO createReqVO) {
        // 校验父分类编号的有效性
        validateParentProductCategory(null, createReqVO.getParentId());
        // 校验分类名称的唯一性
        validateProductCategoryNameUnique(null, createReqVO.getParentId(), createReqVO.getName());

        // 插入
        ErpProductCategoryDO category = BeanUtils.toBean(createReqVO, ErpProductCategoryDO.class);
        erpProductCategoryMapper.insert(category);
        // 返回
        return category.getId();
    }

    @Override
    public void updateProductCategory(ErpProductCategorySaveReqVO updateReqVO) {
        // 校验存在
        validateProductCategoryExists(updateReqVO.getId());
        // 校验父分类编号的有效性
        validateParentProductCategory(updateReqVO.getId(), updateReqVO.getParentId());
        // 校验分类名称的唯一性
        validateProductCategoryNameUnique(updateReqVO.getId(), updateReqVO.getParentId(), updateReqVO.getName());

        // 更新
        ErpProductCategoryDO updateObj = BeanUtils.toBean(updateReqVO, ErpProductCategoryDO.class);
        erpProductCategoryMapper.updateById(updateObj);
    }

    @Override
    public void deleteProductCategory(Long id) {
        // 1.1 校验存在
        validateProductCategoryExists(id);
        // 1.2 校验是否有子产品分类
        if (erpProductCategoryMapper.selectCountByParentId(id) > 0) {
            throw exception(PRODUCT_CATEGORY_EXITS_CHILDREN);
        }
        // 1.3 校验是否有产品
        if (productService.getProductCountByCategoryId(id) > 0) {
            throw exception(PRODUCT_CATEGORY_EXITS_PRODUCT);
        }
        // 2. 删除
        erpProductCategoryMapper.deleteById(id);
    }

    /**
     * 校验产品分类存在
     *
     * @param id 编号
     */
    @VisibleForTesting
    void validateProductCategoryExists(Long id) {
        if (erpProductCategoryMapper.selectById(id) == null) {
            throw exception(PRODUCT_CATEGORY_NOT_EXISTS);
        }
    }

    /**
     * 校验父分类：不能是自己，必须存在，且不能是自己的子孙分类
     *
     * @param id 分类编号，新增时为空
     * @param parentId 父分类编号，为空或根节点时不校验
     */
    @VisibleForTesting
    void validateParentProductCategory(Long id, Long parentId) {
        if (parentId == null || ErpProductCategoryDO.PARENT_ID_ROOT.equals(parentId)) {
            return;
        }
        // 1. 不能设置自己为父产品分类
        if (ObjUtil.equals(id, parentId)) {
            throw exception(PRODUCT_CATEGORY_PARENT_ERROR);
        }
        // 2. 父产品分类不存在
        ErpProductCategoryDO parentCategory = erpProductCategoryMapper.selectById(parentId);
        if (parentCategory == null) {
            throw exception(PRODUCT_CATEGORY_PARENT_NOT_EXITS);
        }
        // 3. 递归校验父产品分类，如果父产品分类是自己的子产品分类，则报错，避免形成环路
        if (id == null) { // id 为空，说明新增，不需要考虑环路
            return;
        }
        for (int i = 0; i < Short.MAX_VALUE; i++) {
            // 3.1 校验环路
            parentId = parentCategory.getParentId();
            if (ObjUtil.equals(id, parentId)) {
                throw exception(PRODUCT_CATEGORY_PARENT_IS_CHILD);
            }
            // 3.2 继续递归下一级父产品分类
            if (parentId == null || ErpProductCategoryDO.PARENT_ID_ROOT.equals(parentId)) {
                break;
            }
            parentCategory = erpProductCategoryMapper.selectById(parentId);
            if (parentCategory == null) {
                break;
            }
        }
    }

    /**
     * 校验同一父分类下的分类名称唯一
     *
     * @param id 分类编号，新增时为空
     * @param parentId 父分类编号
     * @param name 分类名称
     */
    @VisibleForTesting
    void validateProductCategoryNameUnique(Long id, Long parentId, String name) {
        ErpProductCategoryDO productCategory = erpProductCategoryMapper.selectByParentIdAndName(parentId, name);
        if (productCategory == null) {
            return;
        }
        // 如果 id 为空，说明不用比较是否为相同 id 的产品分类
        if (id == null) {
            throw exception(PRODUCT_CATEGORY_NAME_DUPLICATE);
        }
        if (ObjUtil.notEqual(productCategory.getId(), id)) {
            throw exception(PRODUCT_CATEGORY_NAME_DUPLICATE);
        }
    }

    @Override
    public ErpProductCategoryDO getProductCategory(Long id) {
        return erpProductCategoryMapper.selectById(id);
    }

    @Override
    public List<ErpProductCategoryDO> getProductCategoryList(ErpProductCategoryListReqVO listReqVO) {
        return erpProductCategoryMapper.selectList(listReqVO);
    }

    @Override
    public List<ErpProductCategoryDO> getProductCategoryList(Collection<Long> ids) {
        return erpProductCategoryMapper.selectByIds(ids);
    }

    @Override
    public ErpProductCategoryDO getProductCategoryByCode(String code) {
        return erpProductCategoryMapper.selectByCode(code);
    }

    @Override
    public List<ErpProductCategoryDO> getProductCategoryListByName(String name) {
        return erpProductCategoryMapper.selectListByName(name);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpImportRespVO importProductCategoryList(List<ErpProductCategoryImportExcelVO> importCategories,
                                                     boolean updateSupport) {
        // 1. 参数校验
        if (CollUtil.isEmpty(importCategories)) {
            throw exception(ERP_IMPORT_LIST_IS_EMPTY);
        }

        // 2. 遍历，逐个创建或更新；单行失败不影响后续行（逐行等值查询，避免 IN 条件超过 1000 条）
        ErpImportRespVO respVO = ErpImportRespVO.builder()
                .createNames(new ArrayList<>()).updateNames(new ArrayList<>())
                .failureNames(new LinkedHashMap<>()).build();
        for (int i = 0; i < importCategories.size(); i++) {
            ErpProductCategoryImportExcelVO item = importCategories.get(i);
            String name = StrUtil.trimToEmpty(item.getName());
            String code = StrUtil.trimToEmpty(item.getCode());
            String parentCode = StrUtil.trimToEmpty(item.getParentCode());
            String key = StrUtil.isNotBlank(name) ? name : (StrUtil.isNotBlank(code) ? code : "第" + (i + 1) + "行");
            try {
                // 3.1 校验必填字段与父分类
                if (StrUtil.isBlank(name)) {
                    respVO.getFailureNames().put(key, "分类名称不能为空");
                    continue;
                }
                if (StrUtil.isBlank(code)) {
                    respVO.getFailureNames().put(key, "分类编码不能为空");
                    continue;
                }
                Long parentId = ErpProductCategoryDO.PARENT_ID_ROOT;
                if (StrUtil.isNotBlank(parentCode)) {
                    ErpProductCategoryDO parentCategory = erpProductCategoryMapper.selectByCode(parentCode);
                    if (parentCategory == null) {
                        respVO.getFailureNames().put(key, "父分类编码[" + parentCode + "]不存在");
                        continue;
                    }
                    parentId = parentCategory.getId();
                }
                // 3.2 状态为空时默认启用
                if (item.getStatus() == null) {
                    item.setStatus(CommonStatusEnum.ENABLE.getStatus());
                }
                ErpProductCategorySaveReqVO saveReqVO = BeanUtils.toBean(item, ErpProductCategorySaveReqVO.class);
                saveReqVO.setName(name);
                saveReqVO.setCode(code);
                saveReqVO.setParentId(parentId);
                // 3.3 按分类编码判断创建 or 更新，并校验同一父分类下名称唯一
                ErpProductCategoryDO existCategory = erpProductCategoryMapper.selectByCode(code);
                ErpProductCategoryDO sameNameCategory = erpProductCategoryMapper.selectByParentIdAndName(parentId, name);
                if (sameNameCategory != null
                        && (existCategory == null || ObjUtil.notEqual(sameNameCategory.getId(), existCategory.getId()))) {
                    respVO.getFailureNames().put(key, "分类名称[" + name + "]已存在");
                    continue;
                }
                if (existCategory != null) {
                    if (!updateSupport) {
                        respVO.getFailureNames().put(key, "分类编码已存在");
                        continue;
                    }
                    saveReqVO.setId(existCategory.getId());
                    updateProductCategory(saveReqVO);
                    respVO.getUpdateNames().add(name);
                } else {
                    createProductCategory(saveReqVO);
                    respVO.getCreateNames().add(name);
                }
            } catch (ServiceException ex) {
                respVO.getFailureNames().put(key, ex.getMessage());
            }
        }
        return respVO;
    }

}

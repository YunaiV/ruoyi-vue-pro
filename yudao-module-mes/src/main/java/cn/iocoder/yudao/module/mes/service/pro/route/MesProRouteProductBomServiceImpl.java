package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.productbom.MesProRouteProductBomSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductBomDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductBomMapper;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdProductBomService;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;

/**
 * MES 工艺路线产品 BOM Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class MesProRouteProductBomServiceImpl implements MesProRouteProductBomService {

    @Resource
    private MesProRouteProductBomMapper routeProductBomMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private MesProRouteService routeService;
    @Resource
    private MesMdItemService itemService;
    @Resource
    private MesMdProductBomService productBomService;

    @Override
    public Long createRouteProductBom(MesProRouteProductBomSaveReqVO createReqVO) {
        // 1. 校验数据
        validateRouteProductBomSaveData(null, createReqVO);

        // 2. 插入
        MesProRouteProductBomDO routeProductBom = BeanUtils.toBean(createReqVO, MesProRouteProductBomDO.class);
        routeProductBomMapper.insert(routeProductBom);
        return routeProductBom.getId();
    }

    @Override
    public void updateRouteProductBom(MesProRouteProductBomSaveReqVO updateReqVO) {
        // 1.1 校验存在
        MesProRouteProductBomDO routeProductBom = validateRouteProductBomExists(updateReqVO.getId());
        // 1.2 校验数据
        updateReqVO.setRouteId(routeProductBom.getRouteId()); // 不允许更换工艺路线
        validateRouteProductBomSaveData(updateReqVO.getId(), updateReqVO);

        // 2. 更新
        MesProRouteProductBomDO updateObj = BeanUtils.toBean(updateReqVO, MesProRouteProductBomDO.class);
        routeProductBomMapper.updateById(updateObj);
    }

    @Override
    public void deleteRouteProductBom(Long id) {
        // 1.1 校验存在
        MesProRouteProductBomDO bom = routeProductBomMapper.selectById(id);
        if (bom == null) {
            throw exception(PRO_ROUTE_PRODUCT_BOM_NOT_EXISTS);
        }
        // 1.2 已启用的工艺路线，不允许操作
        routeService.validateRouteNotEnable(bom.getRouteId());
        // 2. 删除
        routeProductBomMapper.deleteById(id);
    }

    /**
     * 校验工艺路线产品 BOM 存在
     */
    @VisibleForTesting
    MesProRouteProductBomDO validateRouteProductBomExists(Long id) {
        MesProRouteProductBomDO routeProductBom = routeProductBomMapper.selectById(id);
        if (routeProductBom == null) {
            throw exception(PRO_ROUTE_PRODUCT_BOM_NOT_EXISTS);
        }
        return routeProductBom;
    }

    /**
     * 校验保存时的关联数据
     *
     * @param id    记录编号（新增时为 null）
     * @param reqVO 保存请求
     */
    @VisibleForTesting
    void validateRouteProductBomSaveData(Long id, MesProRouteProductBomSaveReqVO reqVO) {
        // 校验已启用的工艺路线，不允许操作
        routeService.validateRouteNotEnable(reqVO.getRouteId());
        // 校验唯一性
        validateBomUnique(id, reqVO.getItemId(), reqVO.getProcessId(), reqVO.getProductId());
        // 校验物料属于产品 BOM
        validateBomItemBelongsToProduct(reqVO.getProductId(), reqVO.getItemId());
    }

    /**
     * 校验「物料 + 工序 + 产品」唯一
     */
    @VisibleForTesting
    void validateBomUnique(Long id, Long itemId, Long processId, Long productId) {
        MesProRouteProductBomDO existing = routeProductBomMapper.selectByUnique(itemId, processId, productId);
        if (existing == null) {
            return;
        }
        if (ObjUtil.notEqual(existing.getId(), id)) {
            throw exception(PRO_ROUTE_PRODUCT_BOM_DUPLICATE);
        }
    }

    /**
     * 校验物料存在且启用，且属于产品的 BOM
     */
    @VisibleForTesting
    void validateBomItemBelongsToProduct(Long productId, Long itemId) {
        itemService.validateItemExistsAndEnable(itemId);
        if (!CollUtil.anyMatch(productBomService.getProductBomListByItemId(productId),
                productBom -> ObjUtil.equal(productBom.getBomItemId(), itemId))) {
            throw exception(MD_PRODUCT_BOM_ITEM_INVALID);
        }
    }

    @Override
    public MesProRouteProductBomDO getRouteProductBom(Long id) {
        return routeProductBomMapper.selectById(id);
    }

    @Override
    public List<MesProRouteProductBomDO> getRouteProductBomList(Long routeId, Long processId, Long productId) {
        return routeProductBomMapper.selectList(routeId, processId, productId);
    }

    @Override
    public void deleteRouteProductBomByRouteId(Long routeId) {
        routeProductBomMapper.deleteByRouteId(routeId);
    }

    @Override
    public void deleteRouteProductBomByRouteIdAndProductId(Long routeId, Long productId) {
        routeProductBomMapper.deleteByRouteIdAndProductId(routeId, productId);
    }

}

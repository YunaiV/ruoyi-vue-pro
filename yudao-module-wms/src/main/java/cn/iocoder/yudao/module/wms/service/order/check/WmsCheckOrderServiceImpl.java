package cn.iocoder.yudao.module.wms.service.order.check;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.number.MoneyUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.module.wms.controller.admin.order.check.vo.detail.WmsCheckOrderDetailSaveReqVO;
import cn.iocoder.yudao.module.wms.controller.admin.order.check.vo.order.WmsCheckOrderPageReqVO;
import cn.iocoder.yudao.module.wms.controller.admin.order.check.vo.order.WmsCheckOrderSaveReqVO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.check.WmsCheckOrderDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.check.WmsCheckOrderDetailDO;
import cn.iocoder.yudao.module.wms.dal.mysql.order.check.WmsCheckOrderMapper;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderTypeEnum;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderStatusEnum;
import cn.iocoder.yudao.module.wms.service.inventory.WmsInventoryService;
import cn.iocoder.yudao.module.wms.service.inventory.bo.WmsInventoryCheckReqBO;
import cn.iocoder.yudao.module.wms.service.md.warehouse.WmsWarehouseService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.*;

/**
 * WMS 盘库单 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class WmsCheckOrderServiceImpl implements WmsCheckOrderService {

    @Resource
    private WmsCheckOrderMapper checkOrderMapper;

    @Resource
    private WmsCheckOrderDetailService checkOrderDetailService;
    @Resource
    private WmsWarehouseService warehouseService;
    @Resource
    private WmsInventoryService inventoryService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createCheckOrder(WmsCheckOrderSaveReqVO createReqVO) {
        // 1. 校验盘库单保存数据
        validateCheckOrderSaveData(createReqVO);

        // 2.1 插入盘库单
        WmsCheckOrderDO order = BeanUtils.toBean(createReqVO, WmsCheckOrderDO.class);
        order.setStatus(WmsOrderStatusEnum.PREPARE.getStatus());
        fillCheckOrderTotal(order, createReqVO);
        checkOrderMapper.insert(order);
        // 2.2 插入盘库单明细
        checkOrderDetailService.createCheckOrderDetailList(order.getId(), createReqVO);
        return order.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCheckOrder(WmsCheckOrderSaveReqVO updateReqVO) {
        // 1. 校验盘库单保存数据
        validateCheckOrderPrepare(updateReqVO.getId());
        validateCheckOrderSaveData(updateReqVO);

        // 2.1 更新盘库单
        WmsCheckOrderDO updateObj = BeanUtils.toBean(updateReqVO, WmsCheckOrderDO.class)
                .setStatus(WmsOrderStatusEnum.PREPARE.getStatus());
        fillCheckOrderTotal(updateObj, updateReqVO);
        int updateCount = checkOrderMapper.updateByIdAndStatus(updateReqVO.getId(),
                WmsOrderStatusEnum.PREPARE.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(CHECK_ORDER_STATUS_NOT_PREPARE);
        }
        // 2.2 更新盘库单明细
        checkOrderDetailService.updateCheckOrderDetailList(updateReqVO.getId(), updateReqVO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCheckOrder(Long id) {
        // 1. 校验存在，且可删除
        WmsCheckOrderDO order = validateCheckOrderExists(id);
        if (ObjectUtils.notEqualsAny(order.getStatus(),
                WmsOrderStatusEnum.PREPARE.getStatus(), WmsOrderStatusEnum.CANCELED.getStatus())) {
            throw exception(CHECK_ORDER_STATUS_NOT_DELETABLE);
        }

        // 2.1 删除盘库单
        checkOrderMapper.deleteById(id);
        // 2.2 删除盘库单明细
        checkOrderDetailService.deleteCheckOrderDetailByOrderId(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeCheckOrder(Long id) {
        // 1.1 校验存在，且草稿
        WmsCheckOrderDO order = validateCheckOrderPrepare(id);
        // 1.2 校验盘库单明细存在
        List<WmsCheckOrderDetailDO> details = checkOrderDetailService.validateCheckOrderDetailListExists(id);

        // 2. 完成盘库单
        if (checkOrderMapper.updateByIdAndStatus(id, WmsOrderStatusEnum.PREPARE.getStatus(),
                new WmsCheckOrderDO().setStatus(WmsOrderStatusEnum.FINISHED.getStatus())) == 0) {
            throw exception(CHECK_ORDER_STATUS_NOT_PREPARE);
        }

        // 3. 盘点库存
        inventoryService.checkInventory(buildCheckInventoryReqBO(order, details));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelCheckOrder(Long id) {
        // 1. 校验存在，且草稿
        validateCheckOrderPrepare(id);

        // 2. 作废盘库单
        if (checkOrderMapper.updateByIdAndStatus(id, WmsOrderStatusEnum.PREPARE.getStatus(),
                new WmsCheckOrderDO().setStatus(WmsOrderStatusEnum.CANCELED.getStatus())) == 0) {
            throw exception(CHECK_ORDER_STATUS_NOT_PREPARE);
        }
    }

    @Override
    public WmsCheckOrderDO getCheckOrder(Long id) {
        return checkOrderMapper.selectById(id);
    }

    @Override
    public PageResult<WmsCheckOrderDO> getCheckOrderPage(WmsCheckOrderPageReqVO pageReqVO) {
        return checkOrderMapper.selectPage(pageReqVO);
    }

    @Override
    public long getCheckOrderCountByWarehouseId(Long warehouseId) {
        return checkOrderMapper.selectCountByWarehouseId(warehouseId);
    }

    /**
     * 校验盘库单的保存数据：单号唯一、仓库存在
     *
     * @param reqVO 盘库单保存信息
     */
    @VisibleForTesting
    void validateCheckOrderSaveData(WmsCheckOrderSaveReqVO reqVO) {
        // 校验盘库单号唯一
        validateCheckOrderNoUnique(reqVO.getId(), reqVO.getNo());
        // 校验仓库存在
        warehouseService.validateWarehouseExists(reqVO.getWarehouseId());
    }

    /**
     * 校验盘库单号唯一
     *
     * @param id 盘库单编号，新增时为空
     * @param no 盘库单号
     */
    @VisibleForTesting
    void validateCheckOrderNoUnique(Long id, String no) {
        WmsCheckOrderDO order = checkOrderMapper.selectByNo(no);
        if (order == null) {
            return;
        }
        if (ObjUtil.notEqual(order.getId(), id)) {
            throw exception(CHECK_ORDER_NO_DUPLICATE);
        }
    }

    /**
     * 计算并填充盘库单的盈亏数量、总金额（账面数量 × 单价）、实际金额（实盘数量 × 单价）
     *
     * 没有单价的明细只计入盈亏数量，不计入两个金额
     *
     * @param order 盘库单
     * @param reqVO 盘库单保存信息
     */
    private void fillCheckOrderTotal(WmsCheckOrderDO order, WmsCheckOrderSaveReqVO reqVO) {
        BigDecimal totalQuantity = BigDecimal.ZERO;
        BigDecimal totalPrice = BigDecimal.ZERO;
        BigDecimal actualPrice = BigDecimal.ZERO;
        if (CollUtil.isNotEmpty(reqVO.getDetails())) {
            for (WmsCheckOrderDetailSaveReqVO detail : reqVO.getDetails()) {
                BigDecimal differenceQuantity = calculateDifferenceQuantity(detail.getQuantity(), detail.getCheckQuantity());
                totalQuantity = totalQuantity.add(differenceQuantity);
                if (detail.getPrice() == null) {
                    continue;
                }
                if (detail.getQuantity() != null) {
                    totalPrice = totalPrice.add(MoneyUtils.priceMultiply(detail.getPrice(), detail.getQuantity()));
                }
                if (detail.getCheckQuantity() != null) {
                    actualPrice = actualPrice.add(MoneyUtils.priceMultiply(detail.getPrice(), detail.getCheckQuantity()));
                }
            }
        }
        order.setTotalQuantity(totalQuantity).setTotalPrice(totalPrice).setActualPrice(actualPrice);
    }

    /**
     * 计算盈亏数量：实盘数量 - 账面数量，任一为空时按 0 处理
     *
     * @param quantity 账面数量
     * @param checkQuantity 实盘数量
     * @return 盈亏数量
     */
    private BigDecimal calculateDifferenceQuantity(BigDecimal quantity, BigDecimal checkQuantity) {
        if (quantity == null || checkQuantity == null) {
            return BigDecimal.ZERO;
        }
        return checkQuantity.subtract(quantity);
    }

    /**
     * 校验盘库单存在
     *
     * @param id 盘库单编号
     * @return 盘库单
     */
    @VisibleForTesting
    WmsCheckOrderDO validateCheckOrderExists(Long id) {
        WmsCheckOrderDO order = id == null ? null : checkOrderMapper.selectById(id);
        if (order == null) {
            throw exception(CHECK_ORDER_NOT_EXISTS);
        }
        return order;
    }

    /**
     * 校验盘库单存在且为草稿状态
     *
     * @param id 盘库单编号
     * @return 盘库单
     */
    @VisibleForTesting
    WmsCheckOrderDO validateCheckOrderPrepare(Long id) {
        WmsCheckOrderDO order = validateCheckOrderExists(id);
        if (ObjUtil.notEqual(order.getStatus(), WmsOrderStatusEnum.PREPARE.getStatus())) {
            throw exception(CHECK_ORDER_STATUS_NOT_PREPARE);
        }
        return order;
    }

    /**
     * 构建库存盘点请求
     *
     * @param order 盘库单
     * @param details 盘库单明细列表
     * @return 库存盘点请求
     */
    private WmsInventoryCheckReqBO buildCheckInventoryReqBO(WmsCheckOrderDO order,
                                                            List<WmsCheckOrderDetailDO> details) {
        return new WmsInventoryCheckReqBO()
                .setOrderId(order.getId()).setOrderNo(order.getNo())
                .setOrderType(WmsOrderTypeEnum.CHECK.getType())
                .setItems(BeanUtils.toBean(details, WmsInventoryCheckReqBO.Item.class));
    }

}

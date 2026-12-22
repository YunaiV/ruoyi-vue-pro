package cn.iocoder.yudao.module.wms.service.order.receipt;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.number.MoneyUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.module.wms.controller.admin.order.receipt.vo.detail.WmsReceiptOrderDetailSaveReqVO;
import cn.iocoder.yudao.module.wms.controller.admin.order.receipt.vo.order.WmsReceiptOrderPageReqVO;
import cn.iocoder.yudao.module.wms.controller.admin.order.receipt.vo.order.WmsReceiptOrderSaveReqVO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.receipt.WmsReceiptOrderDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.receipt.WmsReceiptOrderDetailDO;
import cn.iocoder.yudao.module.wms.dal.mysql.order.receipt.WmsReceiptOrderMapper;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderTypeEnum;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderStatusEnum;
import cn.iocoder.yudao.module.wms.service.inventory.WmsInventoryService;
import cn.iocoder.yudao.module.wms.service.inventory.bo.WmsInventoryChangeReqBO;
import cn.iocoder.yudao.module.wms.service.md.merchant.WmsMerchantService;
import cn.iocoder.yudao.module.wms.service.md.warehouse.WmsWarehouseService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.*;

/**
 * WMS 入库单 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class WmsReceiptOrderServiceImpl implements WmsReceiptOrderService {

    @Resource
    private WmsReceiptOrderMapper receiptOrderMapper;

    @Resource
    private WmsReceiptOrderDetailService receiptOrderDetailService;
    @Resource
    private WmsWarehouseService warehouseService;
    @Resource
    private WmsMerchantService merchantService;
    @Resource
    private WmsInventoryService inventoryService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createReceiptOrder(WmsReceiptOrderSaveReqVO createReqVO) {
        // 1. 校验入库单保存数据
        validateReceiptOrderSaveData(createReqVO);

        // 2.1 插入入库单
        WmsReceiptOrderDO order = BeanUtils.toBean(createReqVO, WmsReceiptOrderDO.class);
        order.setStatus(WmsOrderStatusEnum.PREPARE.getStatus());
        fillReceiptOrderTotal(order, createReqVO);
        receiptOrderMapper.insert(order);
        // 2.2 插入入库单明细
        receiptOrderDetailService.createReceiptOrderDetailList(order.getId(), createReqVO);
        return order.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateReceiptOrder(WmsReceiptOrderSaveReqVO updateReqVO) {
        // 1. 校验入库单保存数据
        validateReceiptOrderPrepare(updateReqVO.getId());
        validateReceiptOrderSaveData(updateReqVO);

        // 2.1 更新入库单
        WmsReceiptOrderDO updateObj = BeanUtils.toBean(updateReqVO, WmsReceiptOrderDO.class)
                .setStatus(WmsOrderStatusEnum.PREPARE.getStatus());
        fillReceiptOrderTotal(updateObj, updateReqVO);
        int updateCount = receiptOrderMapper.updateByIdAndStatus(updateReqVO.getId(),
                WmsOrderStatusEnum.PREPARE.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(RECEIPT_ORDER_STATUS_NOT_PREPARE);
        }
        // 2.2 更新入库单明细
        receiptOrderDetailService.updateReceiptOrderDetailList(updateReqVO.getId(), updateReqVO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReceiptOrder(Long id) {
        // 1. 校验存在，且可删除
        WmsReceiptOrderDO order = validateReceiptOrderExists(id);
        if (ObjectUtils.notEqualsAny(order.getStatus(),
                WmsOrderStatusEnum.PREPARE.getStatus(), WmsOrderStatusEnum.CANCELED.getStatus())) {
            throw exception(RECEIPT_ORDER_STATUS_NOT_DELETABLE);
        }

        // 2.1 删除入库单
        receiptOrderMapper.deleteById(id);
        // 2.2 删除入库单明细
        receiptOrderDetailService.deleteReceiptOrderDetailByOrderId(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeReceiptOrder(Long id) {
        // 1.1 校验存在，且草稿
        WmsReceiptOrderDO order = validateReceiptOrderPrepare(id);
        // 1.2 校验入库单明细存在
        List<WmsReceiptOrderDetailDO> details = receiptOrderDetailService.validateReceiptOrderDetailListExists(id);

        // 2. 完成入库单
        if (receiptOrderMapper.updateByIdAndStatus(id, WmsOrderStatusEnum.PREPARE.getStatus(),
                new WmsReceiptOrderDO().setStatus(WmsOrderStatusEnum.FINISHED.getStatus())) == 0) {
            throw exception(RECEIPT_ORDER_STATUS_NOT_PREPARE);
        }

        // 3. 写入库存
        createInventory(order, details);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelReceiptOrder(Long id) {
        // 1. 校验存在，且草稿
        validateReceiptOrderPrepare(id);

        // 2. 作废入库单
        if (receiptOrderMapper.updateByIdAndStatus(id, WmsOrderStatusEnum.PREPARE.getStatus(),
                new WmsReceiptOrderDO().setStatus(WmsOrderStatusEnum.CANCELED.getStatus())) == 0) {
            throw exception(RECEIPT_ORDER_STATUS_NOT_PREPARE);
        }
    }

    @Override
    public WmsReceiptOrderDO getReceiptOrder(Long id) {
        return receiptOrderMapper.selectById(id);
    }

    @Override
    public PageResult<WmsReceiptOrderDO> getReceiptOrderPage(WmsReceiptOrderPageReqVO pageReqVO) {
        return receiptOrderMapper.selectPage(pageReqVO);
    }

    @Override
    public long getReceiptOrderCountByMerchantId(Long merchantId) {
        return receiptOrderMapper.selectCountByMerchantId(merchantId);
    }

    @Override
    public long getReceiptOrderCountByWarehouseId(Long warehouseId) {
        return receiptOrderMapper.selectCountByWarehouseId(warehouseId);
    }

    /**
     * 校验入库单的保存数据：单号唯一、仓库存在；有供应商时，校验往来企业是供应商
     *
     * @param reqVO 入库单保存信息
     */
    @VisibleForTesting
    void validateReceiptOrderSaveData(WmsReceiptOrderSaveReqVO reqVO) {
        // 校验入库单号唯一
        validateReceiptOrderNoUnique(reqVO.getId(), reqVO.getNo());
        // 校验仓库存在
        warehouseService.validateWarehouseExists(reqVO.getWarehouseId());
        // 校验供应商类型
        if (reqVO.getMerchantId() != null) {
            merchantService.validateSupplierMerchantExists(reqVO.getMerchantId());
        }
    }

    /**
     * 校验入库单号唯一
     *
     * @param id 入库单编号，新增时为空
     * @param no 入库单号
     */
    @VisibleForTesting
    void validateReceiptOrderNoUnique(Long id, String no) {
        WmsReceiptOrderDO order = receiptOrderMapper.selectByNo(no);
        if (order == null) {
            return;
        }
        if (ObjUtil.notEqual(order.getId(), id)) {
            throw exception(RECEIPT_ORDER_NO_DUPLICATE);
        }
    }

    /**
     * 计算并填充入库单的总数量、总金额
     *
     * 明细的行金额为空时，按单价 × 数量计算；仍为空的明细不计入总金额
     *
     * @param order 入库单
     * @param reqVO 入库单保存信息
     */
    private void fillReceiptOrderTotal(WmsReceiptOrderDO order, WmsReceiptOrderSaveReqVO reqVO) {
        BigDecimal totalQuantity = BigDecimal.ZERO;
        BigDecimal totalPrice = BigDecimal.ZERO;
        if (CollUtil.isNotEmpty(reqVO.getDetails())) {
            for (WmsReceiptOrderDetailSaveReqVO detail : reqVO.getDetails()) {
                if (detail.getQuantity() != null) {
                    totalQuantity = totalQuantity.add(detail.getQuantity());
                }
                BigDecimal detailTotalPrice = getDetailTotalPrice(detail.getQuantity(), detail.getPrice(),
                        detail.getTotalPrice());
                if (detailTotalPrice != null) {
                    totalPrice = totalPrice.add(detailTotalPrice);
                }
            }
        }
        order.setTotalQuantity(totalQuantity).setTotalPrice(totalPrice);
    }

    /**
     * 获得明细的行金额
     *
     * 优先取明细上已有的行金额；为空时按单价 × 数量计算，单价或数量为空则返回 null
     *
     * @param quantity 数量
     * @param price 单价
     * @param totalPrice 明细上的行金额
     * @return 行金额
     */
    private static BigDecimal getDetailTotalPrice(BigDecimal quantity, BigDecimal price, BigDecimal totalPrice) {
        if (totalPrice != null) {
            return totalPrice;
        }
        return MoneyUtils.priceMultiply(price, quantity);
    }

    /**
     * 校验入库单存在
     *
     * @param id 入库单编号
     * @return 入库单
     */
    @VisibleForTesting
    WmsReceiptOrderDO validateReceiptOrderExists(Long id) {
        WmsReceiptOrderDO order = id == null ? null : receiptOrderMapper.selectById(id);
        if (order == null) {
            throw exception(RECEIPT_ORDER_NOT_EXISTS);
        }
        return order;
    }

    /**
     * 校验入库单存在且为草稿状态
     *
     * @param id 入库单编号
     * @return 入库单
     */
    @VisibleForTesting
    WmsReceiptOrderDO validateReceiptOrderPrepare(Long id) {
        WmsReceiptOrderDO order = validateReceiptOrderExists(id);
        if (ObjUtil.notEqual(order.getStatus(), WmsOrderStatusEnum.PREPARE.getStatus())) {
            throw exception(RECEIPT_ORDER_STATUS_NOT_PREPARE);
        }
        return order;
    }

    /**
     * 增加入库单对应库存。
     *
     * 入库在库存变更模型中使用正数数量。
     *
     * @param order 入库单
     * @param details 入库单明细列表
     */
    private void createInventory(WmsReceiptOrderDO order, List<WmsReceiptOrderDetailDO> details) {
        List<WmsInventoryChangeReqBO.Item> items = convertList(details,
                detail -> BeanUtils.toBean(detail, WmsInventoryChangeReqBO.Item.class)
                        .setTotalPrice(getDetailTotalPrice(detail.getQuantity(), detail.getPrice(),
                                detail.getTotalPrice())));
        inventoryService.changeInventory(new WmsInventoryChangeReqBO()
                .setOrderId(order.getId()).setOrderNo(order.getNo())
                .setOrderType(WmsOrderTypeEnum.RECEIPT.getType()).setItems(items));
    }

}

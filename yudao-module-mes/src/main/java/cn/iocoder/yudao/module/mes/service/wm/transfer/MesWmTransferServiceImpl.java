package cn.iocoder.yudao.module.mes.service.wm.transfer;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.mes.controller.admin.wm.transfer.vo.MesWmTransferPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.wm.transfer.vo.MesWmTransferSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.materialstock.MesWmMaterialStockDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.transfer.MesWmTransferDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.transfer.MesWmTransferDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.transfer.MesWmTransferLineDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.transfer.MesWmTransferMapper;
import cn.iocoder.yudao.module.mes.enums.MesBizTypeConstants;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransactionTypeEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransferStatusEnum;
import cn.iocoder.yudao.module.mes.service.wm.materialstock.MesWmMaterialStockService;
import cn.iocoder.yudao.module.mes.service.wm.stocktaking.task.MesWmStockTakingTaskService;
import cn.iocoder.yudao.module.mes.service.wm.transaction.MesWmTransactionService;
import cn.iocoder.yudao.module.mes.service.wm.transaction.bo.MesWmTransactionSaveReqBO;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;

/**
 * MES 转移单 Service 实现类
 */
@Service
@Validated
public class MesWmTransferServiceImpl implements MesWmTransferService {

    /**
     * 配送转移单冻结着来源库存的状态：从提交后，到完成、取消前
     */
    private static final List<Integer> FROZEN_STATUSES = Arrays.asList(
            MesWmTransferStatusEnum.UNCONFIRMED.getStatus(), MesWmTransferStatusEnum.APPROVING.getStatus(),
            MesWmTransferStatusEnum.APPROVED.getStatus());

    @Resource
    private MesWmTransferMapper transferMapper;

    @Resource
    private MesWmTransferLineService transferLineService;
    @Resource
    private MesWmTransferDetailService transferDetailService;
    @Resource
    private MesWmMaterialStockService materialStockService;
    @Resource
    private MesWmTransactionService wmTransactionService;
    @Resource
    private MesWmStockTakingTaskService stockTakingTaskService;

    @Override
    public Long createTransfer(MesWmTransferSaveReqVO createReqVO) {
        // 校验编码唯一
        validateCodeUnique(null, createReqVO.getCode());

        // 插入
        MesWmTransferDO transfer = BeanUtils.toBean(createReqVO, MesWmTransferDO.class);
        transfer.setStatus(MesWmTransferStatusEnum.PREPARE.getStatus());
        transferMapper.insert(transfer);
        return transfer.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class) // 校验时会锁定转移单，避免提交期间配送方式被变更
    public void updateTransfer(MesWmTransferSaveReqVO updateReqVO) {
        // 校验存在 + 草稿状态
        validateTransferExistsAndDraft(updateReqVO.getId());
        // 校验编码唯一
        validateCodeUnique(updateReqVO.getId(), updateReqVO.getCode());

        // 更新
        MesWmTransferDO updateObj = BeanUtils.toBean(updateReqVO, MesWmTransferDO.class);
        transferMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteTransfer(Long id) {
        // 校验存在 + 草稿状态
        validateTransferExistsAndDraft(id);

        // 级联删除明细和行
        transferDetailService.deleteTransferDetailByTransferId(id);
        transferLineService.deleteTransferLineByTransferId(id);
        // 删除
        transferMapper.deleteById(id);
    }

    @Override
    public MesWmTransferDO getTransfer(Long id) {
        return transferMapper.selectById(id);
    }

    @Override
    public PageResult<MesWmTransferDO> getTransferPage(MesWmTransferPageReqVO pageReqVO) {
        return transferMapper.selectPage(pageReqVO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitTransfer(Long id) {
        // 校验存在 + 草稿状态
        MesWmTransferDO transfer = validateTransferExistsAndDraft(id);
        List<MesWmTransferLineDO> lines = transferLineService.getTransferLineListByTransferId(id);
        if (CollUtil.isEmpty(lines)) {
            throw exception(WM_TRANSFER_NO_LINE);
        }

        // 配送模式下，独占冻结来源库存
        if (Boolean.TRUE.equals(transfer.getDeliveryFlag())) {
            freezeTransferLineStocks(id, lines);
        }

        // 配送模式下，提交后如果未确认，则进入待确认状态；否则直接进入待上架状态
        if (Boolean.TRUE.equals(transfer.getDeliveryFlag()) && !Boolean.TRUE.equals(transfer.getConfirmFlag())) {
            transfer.setStatus(MesWmTransferStatusEnum.UNCONFIRMED.getStatus()).setConfirmFlag(false);
        } else {
            transfer.setStatus(MesWmTransferStatusEnum.APPROVING.getStatus());
        }
        transferMapper.updateById(transfer);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmTransfer(Long id) {
        // 校验存在 + 待确认状态
        MesWmTransferDO transfer = validateTransferExistsAndConfirm(id);

        // 更新状态：待确认 → 待上架
        transfer.setStatus(MesWmTransferStatusEnum.APPROVING.getStatus());
        transfer.setConfirmFlag(true);
        transferMapper.updateById(transfer);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void stockTransfer(Long id) {
        // 1.1 校验存在
        MesWmTransferDO transfer = validateTransferExistsAndApproving(id);
        List<MesWmTransferLineDO> lines = transferLineService.getTransferLineListByTransferId(id);
        if (CollUtil.isEmpty(lines)) {
            throw exception(WM_TRANSFER_NO_LINE);
        }
        // 1.2 检查每个行的明细数量是否完成上架
        for (MesWmTransferLineDO line : lines) {
            List<MesWmTransferDetailDO> details = transferDetailService.getTransferDetailListByLineId(line.getId());
            BigDecimal totalDetailQty = CollectionUtils.getSumValue(details,
                    MesWmTransferDetailDO::getQuantity, BigDecimal::add, BigDecimal.ZERO);
            if (line.getQuantity() != null && totalDetailQty.compareTo(line.getQuantity()) != 0) {
                throw exception(WM_TRANSFER_DETAIL_QUANTITY_MISMATCH);
            }
        }

        // 2. 更新状态：待上架 → 待执行
        transfer.setStatus(MesWmTransferStatusEnum.APPROVED.getStatus());
        transferMapper.updateById(transfer);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishTransfer(Long id) {
        // 1.1 校验存在 + 待执行状态
        MesWmTransferDO transfer = validateTransferExistsAndApproved(id);
        List<MesWmTransferLineDO> lines = transferLineService.getTransferLineListByTransferId(id);
        if (CollUtil.isEmpty(lines)) {
            throw exception(WM_TRANSFER_NO_LINE);
        }
        // 1.2 预加载所有明细，按 lineId 分组，避免 N+1 查询
        List<MesWmTransferDetailDO> allDetails = transferDetailService.getTransferDetailListByTransferId(id);
        Map<Long, List<MesWmTransferDetailDO>> detailMap = CollectionUtils.convertMultiMap(
                allDetails, MesWmTransferDetailDO::getLineId);

        // 2. 配送模式下，先解除本单对来源库存的冻结，否则无法出库。后续步骤失败时，随事务一起回滚
        if (Boolean.TRUE.equals(transfer.getDeliveryFlag())) {
            validateDeliveryDetails(lines, detailMap);
            unfreezeTransferLineStocksForFinish(id, lines);
        }

        // 3. 创建库存事务（调拨移出 + 调拨移入）
        createTransferTransactions(transfer, lines, detailMap);

        // 4. 更新状态：待执行 → 已完成
        transfer.setStatus(MesWmTransferStatusEnum.FINISHED.getStatus());
        transferMapper.updateById(transfer);
    }

    /**
     * 创建调拨事务：基于 detail (明细) 的视角，不是纯粹的 line（行）的视角。
     * 因为明细才代表了实际调往各个目标仓位的动作，所以每条明細产生一笔出库（MOVE_OUT）和一笔入库（MOVE_IN）。
     */
    private void createTransferTransactions(MesWmTransferDO transfer, List<MesWmTransferLineDO> lines,
                                            Map<Long, List<MesWmTransferDetailDO>> detailMap) {
        // 遍历行和对应的明细，创建事务
        for (MesWmTransferLineDO line : lines) {
            List<MesWmTransferDetailDO> details = detailMap.getOrDefault(line.getId(), Collections.emptyList());
            for (MesWmTransferDetailDO detail : details) {
                // 1. 先执行出库：调拨移出（从源仓库扣减库存），出库数量基于当前明细的数量
                Long outTransactionId = wmTransactionService.createTransaction(new MesWmTransactionSaveReqBO()
                        .setType(MesWmTransactionTypeEnum.MOVE_OUT.getType()).setItemId(line.getItemId())
                        .setQuantity(detail.getQuantity().negate()) // 库存减少（按 detail 的数量出）
                        .setBatchId(line.getBatchId())
                        .setWarehouseId(line.getFromWarehouseId()).setLocationId(line.getFromLocationId()).setAreaId(line.getFromAreaId())
                        .setBizType(MesBizTypeConstants.WM_TRANSFER_OUT).setBizId(transfer.getId())
                        .setBizCode(transfer.getCode()).setBizLineId(line.getId()));
                // 2. 再执行入库：调拨移入（向目标仓库增加库存），入库数量等于相同明细的数量
                wmTransactionService.createTransaction(new MesWmTransactionSaveReqBO()
                        .setType(MesWmTransactionTypeEnum.MOVE_IN.getType()).setItemId(line.getItemId()) // 物料信息来自 line
                        .setQuantity(detail.getQuantity()) // 库存增加（按 detail 的数量入）
                        .setBatchId(line.getBatchId()) // 批次信息来自 line
                        .setWarehouseId(detail.getToWarehouseId()).setLocationId(detail.getToLocationId()).setAreaId(detail.getToAreaId())
                        .setBizType(MesBizTypeConstants.WM_TRANSFER_IN).setBizId(transfer.getId())
                        .setBizCode(transfer.getCode()).setBizLineId(line.getId())
                        .setRelatedTransactionId(outTransactionId)); // 关联本次的具体出库事务
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelTransfer(Long id) {
        // 校验存在 + 非已完成/已取消状态
        MesWmTransferDO transfer = validateTransferExistsAndNotFinished(id);

        // 配送模式下，取消时需解除本单的冻结。草稿还没有冻结过库存，不能解冻
        if (Boolean.TRUE.equals(transfer.getDeliveryFlag())
                && ObjUtil.notEqual(MesWmTransferStatusEnum.PREPARE.getStatus(), transfer.getStatus())) {
            unfreezeTransferLineStocksForCancel(id);
        }

        // 更新状态 → 已取消
        transfer.setStatus(MesWmTransferStatusEnum.CANCELED.getStatus());
        transferMapper.updateById(transfer);
    }

    @Override
    public MesWmTransferDO validateTransferEditable(Long id) {
        MesWmTransferDO transfer = transferMapper.selectByIdForUpdate(id);
        if (transfer == null) {
            throw exception(WM_TRANSFER_NOT_EXISTS);
        }
        if (!MesWmTransferStatusEnum.PREPARE.getStatus().equals(transfer.getStatus())) {
            throw exception(WM_TRANSFER_NOT_EDITABLE);
        }
        return transfer;
    }

    @Override
    public List<MesWmTransferLineDO> getFrozenTransferLineListByMaterialStockIds(Collection<Long> materialStockIds) {
        List<MesWmTransferLineDO> lines = transferLineService.getTransferLineListByMaterialStockIds(materialStockIds);
        if (CollUtil.isEmpty(lines)) {
            return Collections.emptyList();
        }
        List<MesWmTransferDO> transfers = transferMapper.selectListByIdsAndDeliveryFlagAndStatuses(
                convertSet(lines, MesWmTransferLineDO::getTransferId), true, FROZEN_STATUSES);
        Set<Long> transferIds = convertSet(transfers, MesWmTransferDO::getId);
        return filterList(lines, line -> transferIds.contains(line.getTransferId()));
    }

    // ==================== 私有方法 ====================

    /**
     * 校验转移单编码唯一
     */
    @VisibleForTesting
    void validateCodeUnique(Long id, String code) {
        MesWmTransferDO transfer = transferMapper.selectByCode(code);
        if (transfer == null) {
            return;
        }
        if (ObjUtil.notEqual(transfer.getId(), id)) {
            throw exception(WM_TRANSFER_CODE_DUPLICATE);
        }
    }

    /**
     * 校验转移单存在，且为草稿状态
     */
    @VisibleForTesting
    MesWmTransferDO validateTransferExistsAndDraft(Long id) {
        MesWmTransferDO transfer = transferMapper.selectByIdForUpdate(id);
        if (transfer == null) {
            throw exception(WM_TRANSFER_NOT_EXISTS);
        }
        if (!MesWmTransferStatusEnum.PREPARE.getStatus().equals(transfer.getStatus())) {
            throw exception(WM_TRANSFER_NOT_DRAFT);
        }
        return transfer;
    }

    /**
     * 校验转移单存在，且为待确认状态
     */
    @VisibleForTesting
    MesWmTransferDO validateTransferExistsAndConfirm(Long id) {
        MesWmTransferDO transfer = transferMapper.selectByIdForUpdate(id);
        if (transfer == null) {
            throw exception(WM_TRANSFER_NOT_EXISTS);
        }
        if (!MesWmTransferStatusEnum.UNCONFIRMED.getStatus().equals(transfer.getStatus())) {
            throw exception(WM_TRANSFER_NOT_CONFIRMED);
        }
        return transfer;
    }

    /**
     * 校验转移单存在，且为待上架状态
     */
    @VisibleForTesting
    MesWmTransferDO validateTransferExistsAndApproving(Long id) {
        MesWmTransferDO transfer = transferMapper.selectByIdForUpdate(id);
        if (transfer == null) {
            throw exception(WM_TRANSFER_NOT_EXISTS);
        }
        if (!MesWmTransferStatusEnum.APPROVING.getStatus().equals(transfer.getStatus())) {
            throw exception(WM_TRANSFER_NOT_APPROVING);
        }
        return transfer;
    }

    /**
     * 校验转移单存在，且为待执行状态
     */
    @VisibleForTesting
    MesWmTransferDO validateTransferExistsAndApproved(Long id) {
        MesWmTransferDO transfer = transferMapper.selectByIdForUpdate(id);
        if (transfer == null) {
            throw exception(WM_TRANSFER_NOT_EXISTS);
        }
        if (!MesWmTransferStatusEnum.APPROVED.getStatus().equals(transfer.getStatus())) {
            throw exception(WM_TRANSFER_NOT_APPROVED);
        }
        return transfer;
    }

    /**
     * 校验转移单存在，且不是已完成、已取消状态
     */
    @VisibleForTesting
    MesWmTransferDO validateTransferExistsAndNotFinished(Long id) {
        MesWmTransferDO transfer = transferMapper.selectByIdForUpdate(id);
        if (transfer == null) {
            throw exception(WM_TRANSFER_NOT_EXISTS);
        }
        if (MesWmTransferStatusEnum.FINISHED.getStatus().equals(transfer.getStatus())
                || MesWmTransferStatusEnum.CANCELED.getStatus().equals(transfer.getStatus())) {
            throw exception(WM_TRANSFER_ALREADY_FINISHED);
        }
        return transfer;
    }

    /**
     * 独占冻结转移单行关联的来源库存台账
     */
    private void freezeTransferLineStocks(Long transferId, List<MesWmTransferLineDO> lines) {
        Set<Long> materialStockIds = convertSet(lines, MesWmTransferLineDO::getMaterialStockId);
        // 1. 先冻结再校验：冻结会锁定库存，后续校验的数量不会再被并发修改
        materialStockService.freezeMaterialStockList(materialStockIds);

        // 2.1 校验每行关联的库存，就是完成时实际出库的库存
        for (MesWmTransferLineDO line : lines) {
            validateLineStock(line, line.getQuantity());
        }
        // 2.2 校验没有被其它单据占用
        validateStockNotFrozenByOthers(transferId, materialStockIds);
    }

    /**
     * 完成转移单时，解除本单对来源库存的冻结。无法确认只由本单冻结时，拒绝完成
     */
    private void unfreezeTransferLineStocksForFinish(Long transferId, List<MesWmTransferLineDO> lines) {
        // 1.1 校验每行关联的库存，就是实际出库的库存，且仍被冻结。数量由库存事务校验
        for (MesWmTransferLineDO line : lines) {
            MesWmMaterialStockDO stock = validateLineStock(line, null);
            if (!Boolean.TRUE.equals(stock.getFrozen())) {
                throw exception(WM_TRANSFER_STOCK_NOT_FROZEN);
            }
        }
        // 1.2 校验没有被其它单据占用
        Set<Long> materialStockIds = convertSet(lines, MesWmTransferLineDO::getMaterialStockId);
        validateStockNotFrozenByOthers(transferId, materialStockIds);

        // 2. 解冻
        materialStockService.unfreezeMaterialStockList(materialStockIds);
    }

    /**
     * 取消转移单时，解除本单对来源库存的冻结
     *
     * 行未关联库存、与库存不一致，或库存同时被其它单据占用时，保留冻结，不阻塞取消
     */
    private void unfreezeTransferLineStocksForCancel(Long transferId) {
        List<MesWmTransferLineDO> lines = transferLineService.getTransferLineListByTransferId(transferId);
        List<MesWmMaterialStockDO> stocks = materialStockService.getMaterialStockList(
                convertSet(lines, MesWmTransferLineDO::getMaterialStockId));
        Map<Long, MesWmMaterialStockDO> stockMap = convertMap(stocks, MesWmMaterialStockDO::getId);
        Set<Long> materialStockIds = convertSet(lines, MesWmTransferLineDO::getMaterialStockId,
                line -> isLineStockMatched(line, stockMap.get(line.getMaterialStockId())));
        materialStockIds.removeAll(getStockIdsFrozenByOthers(transferId, materialStockIds));
        materialStockService.unfreezeMaterialStockList(materialStockIds);
    }

    /**
     * 校验转移单行关联的库存存在，且物料、批次、仓库、库区、库位与行一致
     *
     * @param line 转移单行
     * @param quantity 需要的库存数量；为空时不校验数量
     * @return 行关联的库存
     */
    @VisibleForTesting
    MesWmMaterialStockDO validateLineStock(MesWmTransferLineDO line, BigDecimal quantity) {
        return materialStockService.validateSelectedStock(line.getMaterialStockId(), line.getItemId(), line.getBatchId(), null,
                line.getFromWarehouseId(), line.getFromLocationId(), line.getFromAreaId(), quantity);
    }

    /**
     * 判断库存的物料、批次、仓库、库区、库位是否与转移单行一致
     */
    private boolean isLineStockMatched(MesWmTransferLineDO line, MesWmMaterialStockDO stock) {
        return stock != null
                && ObjUtil.equals(stock.getItemId(), line.getItemId())
                && ObjUtil.equals(stock.getBatchId(), line.getBatchId())
                && ObjUtil.equals(stock.getWarehouseId(), line.getFromWarehouseId())
                && ObjUtil.equals(stock.getLocationId(), line.getFromLocationId())
                && ObjUtil.equals(stock.getAreaId(), line.getFromAreaId());
    }

    /**
     * 校验库存没有同时被其它配送转移单、盘点任务冻结
     */
    @VisibleForTesting
    void validateStockNotFrozenByOthers(Long transferId, Collection<Long> materialStockIds) {
        if (CollUtil.isNotEmpty(getStockIdsFrozenByOthers(transferId, materialStockIds))) {
            throw exception(WM_TRANSFER_STOCK_FROZEN_CONFLICT);
        }
    }

    /**
     * 获得同时被其它配送转移单、盘点任务冻结的库存编号
     *
     * 新提交的转移单与它们互斥，这里主要兜底历史上重复冻结的数据
     */
    private Set<Long> getStockIdsFrozenByOthers(Long transferId, Collection<Long> materialStockIds) {
        List<MesWmTransferLineDO> frozenLines = getFrozenTransferLineListByMaterialStockIds(materialStockIds);
        Set<Long> stockIds = convertSet(frozenLines, MesWmTransferLineDO::getMaterialStockId,
                line -> ObjUtil.notEqual(line.getTransferId(), transferId));
        stockIds.addAll(stockTakingTaskService.getFrozenMaterialStockIds(materialStockIds));
        return stockIds;
    }

    /**
     * 校验配送转移单的明细：数量合计等于行数量，物料、批次与实际出库的行一致
     */
    @VisibleForTesting
    void validateDeliveryDetails(List<MesWmTransferLineDO> lines, Map<Long, List<MesWmTransferDetailDO>> detailMap) {
        for (MesWmTransferLineDO line : lines) {
            List<MesWmTransferDetailDO> details = detailMap.getOrDefault(line.getId(), Collections.emptyList());
            BigDecimal totalQuantity = CollectionUtils.getSumValue(details,
                    MesWmTransferDetailDO::getQuantity, BigDecimal::add, BigDecimal.ZERO);
            if (ObjUtil.notEqual(totalQuantity, line.getQuantity())) {
                throw exception(WM_TRANSFER_DETAIL_QUANTITY_MISMATCH);
            }
            // 明细的批次选填，未填时沿用行的批次
            if (CollUtil.anyMatch(details, detail -> ObjUtil.notEqual(detail.getItemId(), line.getItemId())
                    || (detail.getBatchId() != null && ObjUtil.notEqual(detail.getBatchId(), line.getBatchId())))) {
                throw exception(WM_MATERIAL_STOCK_SELECTION_MISMATCH);
            }
        }
    }

}

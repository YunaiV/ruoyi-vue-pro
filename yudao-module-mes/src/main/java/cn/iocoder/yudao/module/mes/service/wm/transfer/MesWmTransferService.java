package cn.iocoder.yudao.module.mes.service.wm.transfer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mes.controller.admin.wm.transfer.vo.MesWmTransferPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.wm.transfer.vo.MesWmTransferSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.transfer.MesWmTransferDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.transfer.MesWmTransferLineDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * MES 转移单 Service 接口
 */
public interface MesWmTransferService {

    /**
     * 新增转移单
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createTransfer(@Valid MesWmTransferSaveReqVO createReqVO);

    /**
     * 更新转移单
     *
     * @param updateReqVO 更新信息
     */
    void updateTransfer(@Valid MesWmTransferSaveReqVO updateReqVO);

    /**
     * 删除转移单
     *
     * @param id 编号
     */
    void deleteTransfer(Long id);

    /**
     * 查询转移单
     *
     * @param id 编号
     * @return 转移单
     */
    MesWmTransferDO getTransfer(Long id);

    /**
     * 查询转移单分页
     *
     * @param pageReqVO 分页查询
     * @return 转移单分页
     */
    PageResult<MesWmTransferDO> getTransferPage(MesWmTransferPageReqVO pageReqVO);

    /**
     * 提交转移单（草稿 → 待确认/待上架）
     *
     * @param id 编号
     */
    void submitTransfer(Long id);

    /**
     * 确认转移单（待确认 → 待上架）
     *
     * @param id 编号
     */
    void confirmTransfer(Long id);

    /**
     * 执行上架（待上架 → 待执行）
     *
     * @param id 编号
     */
    void stockTransfer(Long id);

    /**
     * 完成转移单（待执行 → 已完成）
     *
     * @param id 编号
     */
    void finishTransfer(Long id);

    /**
     * 取消转移单
     *
     * @param id 编号
     */
    void cancelTransfer(Long id);

    /**
     * 校验转移单存在且处于可编辑状态
     *
     * @param id 编号
     * @return 转移单
     */
    MesWmTransferDO validateTransferEditable(Long id);

    /**
     * 查询正在冻结指定库存的配送转移单行列表
     *
     * 配送转移单从提交到完成、取消之前，独占冻结其行关联的来源库存
     *
     * @param materialStockIds 库存台账编号集合
     * @return 转移单行列表
     */
    List<MesWmTransferLineDO> getFrozenTransferLineListByMaterialStockIds(Collection<Long> materialStockIds);

}

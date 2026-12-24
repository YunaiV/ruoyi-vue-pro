package cn.iocoder.yudao.module.mes.service.wm.transfer;

import cn.iocoder.yudao.module.mes.controller.admin.wm.transfer.vo.line.MesWmTransferLineSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.transfer.MesWmTransferLineDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * MES 转移单行 Service 接口
 */
public interface MesWmTransferLineService {

    /**
     * 新增转移单行
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createTransferLine(@Valid MesWmTransferLineSaveReqVO createReqVO);

    /**
     * 更新转移单行
     *
     * @param updateReqVO 更新信息
     */
    void updateTransferLine(@Valid MesWmTransferLineSaveReqVO updateReqVO);

    /**
     * 删除转移单行
     *
     * @param id 编号
     */
    void deleteTransferLine(Long id);

    /**
     * 查询转移单行
     *
     * @param id 编号
     * @return 转移单行
     */
    MesWmTransferLineDO getTransferLine(Long id);

    /**
     * 按转移单编号查询转移单行列表
     *
     * @param transferId 转移单 ID
     * @return 转移单行列表
     */
    List<MesWmTransferLineDO> getTransferLineListByTransferId(Long transferId);

    /**
     * 按库存台账编号查询转移单行列表
     *
     * @param materialStockIds 库存台账编号集合
     * @return 转移单行列表
     */
    List<MesWmTransferLineDO> getTransferLineListByMaterialStockIds(Collection<Long> materialStockIds);

    /**
     * 按转移单编号删除转移单行
     *
     * @param transferId 转移单 ID
     */
    void deleteTransferLineByTransferId(Long transferId);

    /**
     * 校验转移单行是否存在
     *
     * @param id 编号
     * @return 转移单行
     */
    MesWmTransferLineDO validateTransferLineExists(Long id);

}

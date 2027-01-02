package cn.iocoder.yudao.module.mes.service.wm.returnvendor;

import cn.iocoder.yudao.module.mes.controller.admin.wm.returnvendor.vo.detail.MesWmReturnVendorDetailSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.returnvendor.MesWmReturnVendorDetailDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * MES 供应商退货明细 Service 接口
 */
public interface MesWmReturnVendorDetailService {

    /**
     * 新增供应商退货明细
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createReturnVendorDetail(@Valid MesWmReturnVendorDetailSaveReqVO createReqVO);

    /**
     * 更新供应商退货明细
     *
     * @param updateReqVO 更新信息
     */
    void updateReturnVendorDetail(@Valid MesWmReturnVendorDetailSaveReqVO updateReqVO);

    /**
     * 删除供应商退货明细
     *
     * @param id 编号
     */
    void deleteReturnVendorDetail(Long id);

    /**
     * 查询供应商退货明细
     *
     * @param id 编号
     * @return 供应商退货明细
     */
    MesWmReturnVendorDetailDO getReturnVendorDetail(Long id);

    /**
     * 按行编号查询明细列表
     *
     * @param lineId 行 ID
     * @return 明细列表
     */
    List<MesWmReturnVendorDetailDO> getReturnVendorDetailListByLineId(Long lineId);

    /**
     * 按退货单编号查询明细列表
     *
     * @param returnId 退货单ID
     * @return 明细列表
     */
    List<MesWmReturnVendorDetailDO> getReturnVendorDetailListByReturnId(Long returnId);

    /**
     * 按退货单编号删除明细
     *
     * @param returnId 退货单ID
     */
    void deleteReturnVendorDetailByReturnId(Long returnId);

    /**
     * 按行编号删除明细
     *
     * @param lineId 行ID
     */
    void deleteReturnVendorDetailByLineId(Long lineId);

}

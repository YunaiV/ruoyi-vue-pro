package cn.iocoder.yudao.module.mes.service.wm.productproduce;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mes.controller.admin.wm.productproduce.vo.MesWmProductProduceLinePageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.productproduce.MesWmProductProduceLineDO;

import java.util.List;

/**
 * MES 生产入库单行 Service 接口
 */
public interface MesWmProductProduceLineService {

    /**
     * 新增生产入库单行（内部使用）
     *
     * @param line 行数据
     */
    void createProductProduceLine(MesWmProductProduceLineDO line);

    /**
     * 校验生产入库单行存在
     *
     * @param id 行 ID
     * @return 生产入库单行
     */
    MesWmProductProduceLineDO validateProductProduceLineExists(Long id);

    /**
     * 更新生产入库单行（内部使用）
     *
     * @param line 行数据
     */
    void updateProductProduceLine(MesWmProductProduceLineDO line);

    /**
     * 按入库单编号查询生产入库单行列表
     *
     * @param produceId 入库单 ID
     * @return 生产入库单行列表
     */
    List<MesWmProductProduceLineDO> getProductProduceLineListByProduceId(Long produceId);

    /**
     * 按报工记录编号查询生产入库单行列表
     *
     * @param feedbackId 报工记录 ID
     * @return 生产入库单行列表
     */
    List<MesWmProductProduceLineDO> getProductProduceLineListByFeedbackId(Long feedbackId);

    /**
     * 查询生产入库单行分页
     *
     * @param pageReqVO 分页查询参数
     * @return 生产入库单行分页
     */
    PageResult<MesWmProductProduceLineDO> getProductProduceLinePage(MesWmProductProduceLinePageReqVO pageReqVO);

}

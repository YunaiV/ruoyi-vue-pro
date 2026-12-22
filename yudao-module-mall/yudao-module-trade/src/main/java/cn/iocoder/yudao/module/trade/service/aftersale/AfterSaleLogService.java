package cn.iocoder.yudao.module.trade.service.aftersale;


import cn.iocoder.yudao.module.trade.dal.dataobject.aftersale.AfterSaleLogDO;
import cn.iocoder.yudao.module.trade.service.aftersale.bo.AfterSaleLogCreateReqBO;

import java.util.List;

/**
 * 交易售后日志 Service 接口
 *
 * @author 陈賝
 * @since 2023/6/12 14:18
 */
public interface AfterSaleLogService {

    /**
     * 创建售后日志
     *
     * @param createReqBO 日志记录
     * @author 陈賝
     * @since 2023/6/12 14:18
     */
    void createAfterSaleLog(AfterSaleLogCreateReqBO createReqBO);

    /**
     * 查询指定售后的日志列表
     *
     * @param afterSaleId 售后编号
     * @return 售后日志列表
     */
    List<AfterSaleLogDO> getAfterSaleLogListByAfterSaleId(Long afterSaleId);

}

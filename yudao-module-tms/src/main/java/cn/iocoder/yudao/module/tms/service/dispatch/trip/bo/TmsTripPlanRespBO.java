package cn.iocoder.yudao.module.tms.service.dispatch.trip.bo;

import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import lombok.Data;

import java.util.List;

/**
 * TMS 派车方案 Response BO
 *
 * 校验、创建、编辑共用
 *
 * @author 芋道源码
 */
@Data
public class TmsTripPlanRespBO {

    /**
     * 归一化后的配载
     */
    private List<TmsTripOrderDO> tripOrders;
    /**
     * 经停站，按顺序排列
     */
    private List<TmsTripCreateReqVO.Stop> stops;
    /**
     * 禁派原因
     */
    private List<String> errors;
    /**
     * 需要确认的提醒
     */
    private List<String> warnings;

}

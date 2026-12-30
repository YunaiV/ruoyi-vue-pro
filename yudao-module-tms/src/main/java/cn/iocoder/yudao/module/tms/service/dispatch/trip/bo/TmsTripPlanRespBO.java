package cn.iocoder.yudao.module.tms.service.dispatch.trip.bo;

import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import lombok.Data;

import java.util.List;

// TODO DONE @AI：应该拆分 reqBO、resoBO，看看为什么没有遵循噢。agents md 检查下；本类只是 buildTripPlan 的输出，没有对应入参，已改名为 TmsTripPlanRespBO，不需要拆分；其余未带后缀的 BO 一并按用途改名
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

package cn.iocoder.yudao.module.tms.service.transit.execution;

import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripDepartReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopArriveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopFinishReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackEventCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackEventSignReqVO;
import jakarta.validation.Valid;

/**
 * TMS 运输执行 Service 接口
 *
 * 发车、站点到达与完成、签收、在途节点、建立回单的唯一写入方；管理端代操作与司机端共用
 *
 * @author 芋道源码
 */
public interface TmsTransitExecutionService {

    /**
     * 派车单发车
     *
     * @param reqVO 发车信息
     * @param userId 操作人
     */
    void departTrip(@Valid TmsTripDepartReqVO reqVO, Long userId);

    /**
     * 经停站到达
     *
     * @param reqVO 到达信息
     * @param userId 操作人
     */
    void arriveTripStop(@Valid TmsTripStopArriveReqVO reqVO, Long userId);

    /**
     * 经停站装卸完成；卸货站完成时，为未签收的订单建立回单
     *
     * @param reqVO 完成信息
     * @param userId 操作人
     */
    void finishTripStop(@Valid TmsTripStopFinishReqVO reqVO, Long userId);

    /**
     * 登记途经节点，不推进派车单、站点状态
     *
     * @param reqVO 节点信息
     * @param userId 操作人
     * @return 节点编号
     */
    Long createTrackEvent(@Valid TmsTrackEventCreateReqVO reqVO, Long userId);

    /**
     * 登记订单签收，并建立回单
     *
     * @param reqVO 签收信息
     * @param userId 操作人
     * @return 回单编号
     */
    Long signOrder(@Valid TmsTrackEventSignReqVO reqVO, Long userId);

}

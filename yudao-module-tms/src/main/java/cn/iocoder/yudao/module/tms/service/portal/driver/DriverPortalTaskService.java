package cn.iocoder.yudao.module.tms.service.portal.driver;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalPodSubmitReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalStopArriveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalStopCompleteReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalStopRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalTaskDepartReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalTaskPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 司机端出车任务 Service 接口
 *
 * 司机由登录账号的绑定关系确定；全部返回值不含金额
 *
 * @author 芋道源码
 */
public interface DriverPortalTaskService {

    /**
     * 发车
     *
     * @param reqVO 发车信息
     * @param userId 登录用户编号
     */
    void departTask(@Valid DriverPortalTaskDepartReqVO reqVO, Long userId);

    /**
     * 到达站点，不能跳站
     *
     * @param reqVO 到站信息
     * @param userId 登录用户编号
     */
    void arriveStop(@Valid DriverPortalStopArriveReqVO reqVO, Long userId);

    /**
     * 完成本站装卸
     *
     * @param reqVO 装卸信息
     * @param userId 登录用户编号
     */
    void completeStop(@Valid DriverPortalStopCompleteReqVO reqVO, Long userId);

    /**
     * 提交回单，大宗订单需要同时提交磅单
     *
     * @param reqVO 回单信息
     * @param userId 登录用户编号
     */
    void submitPod(@Valid DriverPortalPodSubmitReqVO reqVO, Long userId);

    /**
     * 获得自己的派车单；他人的派车单、改派后的派车单与不存在时一致
     *
     * @param tripId 派车单编号
     * @param userId 登录用户编号
     * @return 派车单
     */
    TmsTripDO getTask(Long tripId, Long userId);

    /**
     * 获得自己的派车单分页
     *
     * @param pageReqVO 分页查询
     * @param userId 登录用户编号
     * @return 派车单分页
     */
    PageResult<TmsTripDO> getTaskPage(DriverPortalTaskPageReqVO pageReqVO, Long userId);

    /**
     * 获得派车单的站点与货物
     *
     * @param trips 派车单列表
     * @return 站点 Map，key 为派车单编号
     */
    Map<Long, List<DriverPortalStopRespVO>> getTaskStopMap(Collection<TmsTripDO> trips);

}

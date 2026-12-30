package cn.iocoder.yudao.module.tms.service.portal.shipper;

import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalExceptionRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalPodRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalTimelineRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 货主端轨迹与回单 Service 接口
 *
 * 只返回与本订单有关的节点，同车其他货主的站点不返回
 *
 * @author 芋道源码
 */
public interface ShipperPortalTransitService {

    /**
     * 获得订单的轨迹时间轴，每个批次一组
     *
     * @param orders 订单列表
     * @return 时间轴 Map，key 为订单编号
     */
    Map<Long, List<ShipperPortalTimelineRespVO>> getTimelineMap(Collection<TmsOrderDO> orders);

    /**
     * 获得自己订单的电子回单列表；未核收时不返回附件编号，磅单不返回
     *
     * @param orderId 订单编号
     * @param userId 登录用户编号
     * @return 电子回单列表
     */
    List<ShipperPortalPodRespVO> getPodList(Long orderId, Long userId);

    /**
     * 获得可下载的回单附件内容
     *
     * @param orderId 订单编号
     * @param podId 回单附件编号
     * @param userId 登录用户编号
     * @return 附件内容
     */
    byte[] getPodContent(Long orderId, String podId, Long userId);

    /**
     * 获得自己订单的异常进度，不含责任方和金额
     *
     * @param orderId 订单编号
     * @param userId 登录用户编号
     * @return 异常进度列表
     */
    List<ShipperPortalExceptionRespVO> getExceptionList(Long orderId, Long userId);

}

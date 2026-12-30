package cn.iocoder.yudao.module.tms.service.portal.driver;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalExceptionCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalExceptionPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.exception.TmsExceptionDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 司机端异常上报 Service 接口
 *
 * 只上报事实，不接收也不返回责任方、金额
 *
 * @author 芋道源码
 */
public interface DriverPortalExceptionService {

    /**
     * 获得可上报异常的派车单：运输中，或完成不超过 24 小时
     *
     * @param userId 登录用户编号
     * @return 派车单列表
     */
    List<TmsTripDO> getReportableTripList(Long userId);

    /**
     * 上报异常
     *
     * @param reqVO 异常信息
     * @param userId 登录用户编号
     * @return 异常编号
     */
    Long createException(@Valid DriverPortalExceptionCreateReqVO reqVO, Long userId);

    /**
     * 获得自己上报的异常；他人上报的异常与不存在时一致
     *
     * @param id 异常编号
     * @param userId 登录用户编号
     * @return 异常
     */
    TmsExceptionDO getException(Long id, Long userId);

    /**
     * 获得自己上报的异常分页
     *
     * @param pageReqVO 分页查询
     * @param userId 登录用户编号
     * @return 异常分页
     */
    PageResult<TmsExceptionDO> getExceptionPage(DriverPortalExceptionPageReqVO pageReqVO, Long userId);

    /**
     * 获得自己上报的异常照片
     *
     * @param id 异常编号
     * @param photoId 照片编号
     * @param userId 登录用户编号
     * @return 照片内容
     */
    byte[] getPhotoContent(Long id, Integer photoId, Long userId);

}

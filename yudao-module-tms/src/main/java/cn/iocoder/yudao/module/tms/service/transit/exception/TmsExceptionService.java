package cn.iocoder.yudao.module.tms.service.transit.exception;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionAdjudicateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionCloseReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionRevokeReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.exception.TmsExceptionDO;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionReportSourceEnum;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * TMS 异常理赔 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsExceptionService {

    /**
     * 上报异常，并锁定上报时的责任方
     *
     * @param createReqVO 异常信息
     * @param reportSource 上报来源
     * @return 编号
     */
    Long createException(@Valid TmsExceptionCreateReqVO createReqVO, TmsExceptionReportSourceEnum reportSource);

    /**
     * 定责，一次生成 0~2 笔费用
     *
     * @param reqVO 定责信息
     * @param userId 审核人
     */
    void adjudicateException(@Valid TmsExceptionAdjudicateReqVO reqVO, Long userId);

    /**
     * 关闭异常，不产生费用
     *
     * @param reqVO 关闭信息
     * @param userId 审核人
     */
    void closeException(@Valid TmsExceptionCloseReqVO reqVO, Long userId);

    /**
     * 撤销定责，删除未入账的费用
     *
     * @param reqVO 撤销信息
     */
    void revokeException(@Valid TmsExceptionRevokeReqVO reqVO);

    /**
     * 获得异常
     *
     * @param id 编号
     * @return 异常
     */
    TmsExceptionDO getException(Long id);

    /**
     * 获得异常分页
     *
     * @param pageReqVO 分页查询
     * @return 异常分页
     */
    PageResult<TmsExceptionDO> getExceptionPage(TmsExceptionPageReqVO pageReqVO);

    /**
     * 获得用户上报的异常分页
     *
     * @param pageParam 分页参数
     * @param statuses 状态数组
     * @param userId 用户编号
     * @return 异常分页
     */
    PageResult<TmsExceptionDO> getExceptionPageByCreator(PageParam pageParam, Long userId,
                                                         Collection<Integer> statuses);

    /**
     * 获得异常列表
     *
     * @param ids 编号数组
     * @return 异常列表
     */
    List<TmsExceptionDO> getExceptionList(Collection<Long> ids);

    /**
     * 获得订单的异常列表
     *
     * @param orderId 订单编号
     * @return 异常列表
     */
    List<TmsExceptionDO> getExceptionListByOrderId(Long orderId);

    /**
     * 获得订单的异常列表
     *
     * @param orderIds 订单编号数组
     * @return 异常列表
     */
    List<TmsExceptionDO> getExceptionListByOrderIds(Collection<Long> orderIds);

    /**
     * 获得派车单的异常列表
     *
     * @param tripId 派车单编号
     * @return 异常列表
     */
    List<TmsExceptionDO> getExceptionListByTripId(Long tripId);

    /**
     * 获得指定状态的异常数量
     *
     * @param status 状态
     * @return 异常数量
     */
    Long getExceptionCountByStatus(Integer status);

}

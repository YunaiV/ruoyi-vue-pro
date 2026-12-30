package cn.iocoder.yudao.module.tms.dal.mysql.dispatch.trip;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackTripPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.track.TmsTrackEventDO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * TMS 派车单 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsTripMapper extends BaseMapperX<TmsTripDO> {

    default PageResult<TmsTripDO> selectPage(TmsTripPageReqVO reqVO) {
        MPJLambdaWrapperX<TmsTripDO> query = new MPJLambdaWrapperX<TmsTripDO>()
                .selectAll(TmsTripDO.class)
                .likeIfPresent(TmsTripDO::getNo, reqVO.getNo())
                .likeIfPresent(TmsTripDO::getVehicleNo, reqVO.getVehicleNo())
                .eqIfPresent(TmsTripDO::getDriverId, reqVO.getDriverId())
                .eqIfPresent(TmsTripDO::getCarrierId, reqVO.getCarrierId())
                .eqIfPresent(TmsTripDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(TmsTripDO::getPlanDepartTime, reqVO.getPlanDepartTime())
                .orderByDesc(TmsTripDO::getId);
        query.isNull(Boolean.TRUE.equals(reqVO.getSelfOperated()), TmsTripDO::getCarrierId);
        // 按订单号过滤，关联配载、订单
        if (StrUtil.isNotEmpty(reqVO.getOrderNo())) {
            query.innerJoin(TmsTripOrderDO.class, TmsTripOrderDO::getTripId, TmsTripDO::getId)
                    .innerJoin(TmsOrderDO.class, TmsOrderDO::getId, TmsTripOrderDO::getOrderId)
                    .like(TmsOrderDO::getNo, reqVO.getOrderNo())
                    .distinct(); // 避免同车多个订单命中时，派车单重复
        }
        return selectJoinPage(reqVO, TmsTripDO.class, query);
    }

    /**
     * 获得在途车次分页，支持按最新节点来源、停滞超时、货主过滤
     *
     * @param reqVO 分页查询
     * @param keywordTripIds 关键字命中订单的派车单编号数组
     * @param delayedTime 停滞超时的界限，发车和在途节点都早于该时间算停滞
     * @return 派车单分页
     */
    default PageResult<TmsTripDO> selectTrackPage(TmsTrackTripPageReqVO reqVO, Collection<Long> keywordTripIds,
                                                  LocalDateTime delayedTime) {
        MPJLambdaWrapperX<TmsTripDO> query = new MPJLambdaWrapperX<TmsTripDO>()
                .selectAll(TmsTripDO.class)
                .likeIfPresent(TmsTripDO::getVehicleNo, reqVO.getVehicleNo())
                .eqIfPresent(TmsTripDO::getStatus, reqVO.getStatus())
                .orderByDesc(TmsTripDO::getId);
        query.in(reqVO.getStatus() == null, TmsTripDO::getStatus, TmsTripStatusEnum.ACTIVE_STATUSES)
                .and(StrUtil.isNotEmpty(reqVO.getKeyword()), item -> item
                        .like(TmsTripDO::getNo, reqVO.getKeyword())
                        .or(CollUtil.isNotEmpty(keywordTripIds), or -> or.in(TmsTripDO::getId, keywordTripIds)));
        // 按最新节点的操作来源过滤，关联在途节点；发生时间相同时，编号大的为最新
        if (reqVO.getOperatorSource() != null) {
            query.innerJoin(TmsTrackEventDO.class, "latest", TmsTrackEventDO::getTripId, TmsTripDO::getId)
                    .eq("latest", TmsTrackEventDO::getOperatorSource, reqVO.getOperatorSource())
                    .notExists(TmsTrackEventDO.class, event -> event
                            .select(TmsTrackEventDO::getId) // 必须指定查询列，否则 MySQL 语法错误
                            .eq(TmsTrackEventDO::getTripId, TmsTripDO::getId)
                            .and(item -> item
                                    .gt(TmsTrackEventDO::getEventTime, "latest", TmsTrackEventDO::getEventTime)
                                    .or(same -> same
                                            .eq(TmsTrackEventDO::getEventTime, "latest", TmsTrackEventDO::getEventTime)
                                            .gt(TmsTrackEventDO::getId, "latest", TmsTrackEventDO::getId))));
        }
        // 按停滞超时过滤：运输中，并且发车和全部在途节点都早于指定时间
        if (Boolean.TRUE.equals(reqVO.getDelayed())) {
            query.eq(TmsTripDO::getStatus, TmsTripStatusEnum.RUNNING.getStatus())
                    .lt(TmsTripDO::getDepartTime, delayedTime)
                    .notExists(TmsTrackEventDO.class, event -> event
                            .select(TmsTrackEventDO::getId) // 必须指定查询列，否则 MySQL 语法错误
                            .eq(TmsTrackEventDO::getTripId, TmsTripDO::getId)
                            .ge(TmsTrackEventDO::getEventTime, delayedTime));
        }
        // 按货主过滤，关联配载、订单
        if (reqVO.getCustomerId() != null) {
            query.innerJoin(TmsTripOrderDO.class, TmsTripOrderDO::getTripId, TmsTripDO::getId)
                    .innerJoin(TmsOrderDO.class, TmsOrderDO::getId, TmsTripOrderDO::getOrderId)
                    .eq(TmsOrderDO::getCustomerId, reqVO.getCustomerId())
                    .distinct(); // 避免同车有该货主的多个订单时，派车单重复
        }
        return selectJoinPage(reqVO, TmsTripDO.class, query);
    }

    default PageResult<TmsTripDO> selectProfitPage(PageParam pageParam, String no, LocalDateTime startTime,
                                                   LocalDateTime endTime) {
        return selectPage(pageParam, new LambdaQueryWrapperX<TmsTripDO>()
                .likeIfPresent(TmsTripDO::getNo, no)
                .betweenIfPresent(TmsTripDO::getCreateTime, startTime, endTime)
                .in(TmsTripDO::getStatus, TmsTripStatusEnum.ACTIVE_STATUSES)
                .orderByDesc(TmsTripDO::getId));
    }

    default PageResult<TmsTripDO> selectPageByDriver(PageParam pageParam, Long driverId, Collection<Integer> statuses) {
        return selectPage(pageParam, new LambdaQueryWrapperX<TmsTripDO>()
                .eq(TmsTripDO::getDriverId, driverId)
                .in(TmsTripDO::getStatus, statuses)
                .orderByDesc(TmsTripDO::getPlanDepartTime)
                .orderByDesc(TmsTripDO::getId));
    }

    default TmsTripDO selectByNo(String no) {
        return selectOne(TmsTripDO::getNo, no);
    }

    default TmsTripDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(TmsTripDO::getId, id);
    }

    default Long selectCountByVehicleId(Long vehicleId) {
        return selectCount(new LambdaQueryWrapperX<TmsTripDO>()
                .eq(TmsTripDO::getVehicleId, vehicleId).or().eq(TmsTripDO::getTrailerId, vehicleId));
    }

    default List<TmsTripDO> selectListByVehicleIdsAndStatus(Collection<Long> vehicleIds, Integer status) {
        return selectList(new LambdaQueryWrapperX<TmsTripDO>()
                .eq(TmsTripDO::getStatus, status)
                .and(query -> query.in(TmsTripDO::getVehicleId, vehicleIds)
                        .or().in(TmsTripDO::getTrailerId, vehicleIds)));
    }

    default List<TmsTripDO> selectListByDriverIdAndStatus(Long driverId, Integer status) {
        return selectList(TmsTripDO::getDriverId, driverId, TmsTripDO::getStatus, status);
    }

    default List<TmsTripDO> selectRecentListByDriverId(Long driverId, LocalDateTime finishTime) {
        return selectList(new LambdaQueryWrapperX<TmsTripDO>()
                .eq(TmsTripDO::getDriverId, driverId)
                .and(query -> query.eq(TmsTripDO::getStatus, TmsTripStatusEnum.RUNNING.getStatus())
                        .or(item -> item.eq(TmsTripDO::getStatus, TmsTripStatusEnum.FINISHED.getStatus())
                                .ge(TmsTripDO::getFinishTime, finishTime)))
                .orderByAsc(TmsTripDO::getStatus)
                .orderByDesc(TmsTripDO::getId));
    }

    default List<TmsTripDO> selectListByNoLike(String no, int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<TmsTripDO>()
                .like(TmsTripDO::getNo, no)
                .orderByDesc(TmsTripDO::getId), limit);
    }

    default int updateByIdAndStatus(Long id, Integer status, TmsTripDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapperX<TmsTripDO>()
                .eq(TmsTripDO::getId, id)
                .eq(TmsTripDO::getStatus, status));
    }

    default int updateCapacityByIdAndStatus(Long id, Integer status, TmsTripDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapperX<TmsTripDO>()
                .eq(TmsTripDO::getId, id)
                .eq(TmsTripDO::getStatus, status)
                .setNullIfAbsent(updateObj, TmsTripDO::getCarrierId, TmsTripDO::getTrailerId,
                        TmsTripDO::getTrailerNo, TmsTripDO::getPriceAgreementId));
    }

}

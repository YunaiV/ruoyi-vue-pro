package cn.iocoder.yudao.module.tms.service.portal.driver;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalExceptionCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalExceptionPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionCreateReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.exception.TmsExceptionDO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionReportSourceEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionStatusEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionTypeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;

/**
 * 司机端异常上报 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class DriverPortalExceptionServiceImpl implements DriverPortalExceptionService {

    /**
     * 完成后仍可上报的小时数
     */
    private static final int FINISHED_REPORT_HOURS = 24;
    // TODO DONE @AI：不做上线噢。其它类似也检查下 agents md 看看呢；已取消 READ_MAX_BYTES 上限，直接传 Long.MAX_VALUE 读取已落库附件（ShipperPortalTransitServiceImpl 同步处理），AGENTS.md 方案 B 第 9 条已约束

    @Resource
    private DriverPortalTaskService driverPortalTaskService;
    @Resource
    private TmsPartyUserService partyUserService;
    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsExceptionService exceptionService;

    @Resource
    private FileApi fileApi;

    @Override
    public List<TmsTripDO> getReportableTripList(Long userId) {
        Long driverId = partyUserService.validateEnabledPartyUser(userId, TmsPartyTypeEnum.DRIVER.getType())
                .getPartyId();
        return tripService.getRecentTripListByDriverId(driverId,
                LocalDateTime.now().minusHours(FINISHED_REPORT_HOURS));
    }

    // ==================== 上报 ====================

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long createException(DriverPortalExceptionCreateReqVO reqVO, Long userId) {
        // 1.1 校验任务属于当前司机，并且可以上报
        TmsTripDO trip = driverPortalTaskService.getTask(reqVO.getTripId(), userId);
        validateTripReportable(trip);
        // 1.2 全损只能由调度登记
        if (TmsExceptionTypeEnum.TOTAL_LOSS.getType().equals(reqVO.getType())) {
            throw exception(EXCEPTION_TYPE_NOT_SUPPORT);
        }

        // 2. 创建异常
        TmsExceptionCreateReqVO createReqVO = new TmsExceptionCreateReqVO().setTripId(trip.getId())
                .setOrderId(reqVO.getOrderId()).setType(reqVO.getType()).setOccurTime(LocalDateTime.now())
                .setDescription(reqVO.getDescription()).setFileUrls(reqVO.getFileUrls());
        return exceptionService.createException(createReqVO, TmsExceptionReportSourceEnum.DRIVER);
    }

    @VisibleForTesting
    void validateTripReportable(TmsTripDO trip) {
        if (TmsTripStatusEnum.RUNNING.getStatus().equals(trip.getStatus())) {
            return;
        }
        if (ObjUtil.notEqual(trip.getStatus(), TmsTripStatusEnum.FINISHED.getStatus())) {
            throw exception(TRIP_STATUS_NOT_ALLOW, TmsTripStatusEnum.getName(trip.getStatus()), "上报异常");
        }
        if (trip.getFinishTime().isBefore(LocalDateTime.now().minusHours(FINISHED_REPORT_HOURS))) {
            throw exception(PORTAL_TRIP_FINISHED_TIMEOUT);
        }
    }

    // ==================== 查询 ====================

    @Override
    public TmsExceptionDO getException(Long id, Long userId) {
        partyUserService.validateEnabledPartyUser(userId, TmsPartyTypeEnum.DRIVER.getType());
        TmsExceptionDO exception = id != null ? exceptionService.getException(id) : null;
        if (exception == null || ObjUtil.notEqual(exception.getCreator(), String.valueOf(userId))
                || ObjUtil.notEqual(exception.getReportSource(), TmsExceptionReportSourceEnum.DRIVER.getSource())) {
            throw exception(EXCEPTION_NOT_EXISTS);
        }
        return exception;
    }

    @Override
    public PageResult<TmsExceptionDO> getExceptionPage(DriverPortalExceptionPageReqVO pageReqVO, Long userId) {
        partyUserService.validateEnabledPartyUser(userId, TmsPartyTypeEnum.DRIVER.getType());
        List<Integer> statuses = null;
        if (pageReqVO.getProgress() != null) {
            statuses = pageReqVO.getProgress() == 0
                    ? Collections.singletonList(TmsExceptionStatusEnum.PENDING.getStatus())
                    : Arrays.asList(TmsExceptionStatusEnum.ADJUDICATED.getStatus(),
                    TmsExceptionStatusEnum.CLOSED.getStatus());
        }
        return exceptionService.getExceptionPageByCreator(pageReqVO, userId, statuses);
    }

    @Override
    public byte[] getPhotoContent(Long id, Integer photoId, Long userId) {
        // 1. 校验照片属于当前司机上报的异常
        TmsExceptionDO exception = getException(id, userId);
        List<String> urls = exception.getFileUrls();
        if (photoId < 0 || photoId >= CollUtil.size(urls)) {
            throw exception(PORTAL_FILE_NOT_EXISTS);
        }
        // 2. 只读取文件服务登记过的照片，不访问任意地址
        String url = StrUtil.subBefore(urls.get(photoId), "?", false);
        byte[] content = fileApi.getFileContentByUrl(url, Long.MAX_VALUE);
        if (content == null) {
            throw exception(PORTAL_FILE_NOT_EXISTS);
        }
        return content;
    }

}

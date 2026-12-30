package cn.iocoder.yudao.module.tms.controller.admin.portal.driver;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileTypeUtil;
import cn.hutool.core.io.FileUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.idempotent.core.annotation.Idempotent;
import cn.iocoder.yudao.framework.idempotent.core.keyresolver.impl.UserIdempotentKeyResolver;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalExceptionCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalExceptionPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalExceptionPageRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalExceptionRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalExceptionTripRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalStopRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.exception.TmsExceptionDO;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionStatusEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.portal.driver.DriverPortalExceptionService;
import cn.iocoder.yudao.module.tms.service.portal.driver.DriverPortalTaskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - TMS 司机端异常上报")
@RestController
@RequestMapping("/tms/portal/driver/exception")
@Validated
public class DriverPortalExceptionController {

    @Resource
    private DriverPortalExceptionService driverPortalExceptionService;
    @Resource
    private DriverPortalTaskService driverPortalTaskService;
    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsOrderService orderService;

    @GetMapping("/trip-simple-list")
    @Operation(summary = "查询可上报异常的任务列表")
    @PreAuthorize("@ss.hasPermission('tms:portal-driver-exception:create')")
    public CommonResult<List<DriverPortalExceptionTripRespVO>> getTripSimpleList() {
        List<TmsTripDO> trips = driverPortalExceptionService.getReportableTripList(getLoginUserId());
        Map<Long, List<DriverPortalStopRespVO>> stopMap = driverPortalTaskService.getTaskStopMap(trips);
        return success(convertList(trips, trip -> new DriverPortalExceptionTripRespVO().setTripId(trip.getId())
                .setTripNo(trip.getNo()).setVehiclePlate(trip.getVehicleNo())
                .setStops(stopMap.get(trip.getId()))));
    }

    @PostMapping("/create")
    @Operation(summary = "上报异常")
    @PreAuthorize("@ss.hasPermission('tms:portal-driver-exception:create')")
    @Idempotent(timeout = 5, keyResolver = UserIdempotentKeyResolver.class, message = "正在提交，请勿重复操作")
    public CommonResult<Long> createException(@Valid @RequestBody DriverPortalExceptionCreateReqVO reqVO) {
        return success(driverPortalExceptionService.createException(reqVO, getLoginUserId()));
    }

    @GetMapping("/page")
    @Operation(summary = "查询上报记录分页")
    @PreAuthorize("@ss.hasPermission('tms:portal-driver-exception:query')")
    public CommonResult<PageResult<DriverPortalExceptionPageRespVO>> getExceptionPage(
            @Valid DriverPortalExceptionPageReqVO pageReqVO) {
        PageResult<TmsExceptionDO> pageResult = driverPortalExceptionService.getExceptionPage(pageReqVO,
                getLoginUserId());
        return success(new PageResult<>(buildExceptionDetailList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询上报记录")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:portal-driver-exception:query')")
    public CommonResult<DriverPortalExceptionRespVO> getException(@RequestParam("id") Long id) {
        TmsExceptionDO tmsException = driverPortalExceptionService.getException(id, getLoginUserId());
        return success(buildExceptionDetail(tmsException));
    }

    @GetMapping("/photo")
    @Operation(summary = "查看现场照片")
    @PreAuthorize("@ss.hasPermission('tms:portal-driver-exception:query')")
    public void getExceptionPhoto(@RequestParam("id") Long id, @RequestParam("photoId") Integer photoId,
                                  HttpServletResponse response) throws IOException {
        // 1. 读取照片，每次重新校验归属
        byte[] content = driverPortalExceptionService.getPhotoContent(id, photoId, getLoginUserId());
        // 2. 输出照片，只允许当前用户短时间缓存
        String type = FileTypeUtil.getType(new ByteArrayInputStream(content));
        String fileName = "photo-" + photoId + "." + type;
        response.setHeader(HttpHeaders.CACHE_CONTROL, "private, max-age=300");
        // H5 下载现场照片时需要跨域读取文件名
        response.addHeader(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, HttpHeaders.CONTENT_DISPOSITION);
        ServletUtils.writeInline(response, fileName, FileUtil.getMimeType(fileName), content);
    }

    // ========== VO 拼装 ==========

    private DriverPortalExceptionRespVO buildExceptionDetail(TmsExceptionDO tmsException) {
        if (tmsException == null) {
            return null;
        }
        // 1. 查询派车单
        TmsTripDO trip = tripService.getTrip(tmsException.getTripId());
        // 2. 拼接结果
        DriverPortalExceptionRespVO vo = new DriverPortalExceptionRespVO()
                .setDescription(tmsException.getDescription())
                .setPhotoIds(IntStream.range(0, CollUtil.size(tmsException.getFileUrls())).boxed()
                        .collect(Collectors.toList()));
        if (tmsException.getOrderId() != null) {
            vo.setOrderNo(orderService.validateOrderExists(tmsException.getOrderId()).getNo());
        }
        fillException(vo, tmsException, trip);
        return vo;
    }

    private List<DriverPortalExceptionPageRespVO> buildExceptionDetailList(List<TmsExceptionDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, TmsTripDO> tripMap = tripService.getTripMap(convertSet(list, TmsExceptionDO::getTripId));
        return convertList(list, item -> fillException(new DriverPortalExceptionPageRespVO(), item,
                tripMap.get(item.getTripId())));
    }

    private DriverPortalExceptionPageRespVO fillException(DriverPortalExceptionPageRespVO vo, TmsExceptionDO item,
                                                          TmsTripDO trip) {
        vo.setId(item.getId()).setExceptionNo(item.getNo()).setExceptionType(item.getType())
                .setTripNo(trip.getNo()).setOccurTime(item.getOccurTime())
                .setPortalProgress(TmsExceptionStatusEnum.PENDING.getStatus().equals(item.getStatus())
                        ? "处理中" : "已处理");
        return vo;
    }

}

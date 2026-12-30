package cn.iocoder.yudao.module.tms.service.md.cert;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.framework.common.util.object.PageUtils;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertExpirePageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertExpireRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.cert.TmsCertDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.dal.mysql.md.cert.TmsCertMapper;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertStateEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.md.cert.bo.TmsCertStateBO;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverService;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleService;
import com.google.common.annotations.VisibleForTesting;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.getMinValue;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.tms.enums.LogRecordConstants.*;

/**
 * TMS 运力证照 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsCertServiceImpl implements TmsCertService {

    @Resource
    private TmsCertMapper certMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsCarrierService carrierService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsVehicleService vehicleService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsDriverService driverService;

    @Override
    public Long createCert(TmsCertSaveReqVO createReqVO) {
        // 1.1 校验数据
        TmsCertDO cert = buildSaveCert(createReqVO);
        // 1.2 校验同类型证照只保留一份
        if (anyMatch(getCertList(cert.getOwnerType(), cert.getOwnerId()),
                item -> item.getCertificateType().equals(cert.getCertificateType()))) {
            throw exception(CERT_TYPE_DUPLICATE);
        }

        // 2. 插入证照
        certMapper.insert(cert);
        return cert.getId();
    }

    @Override
    @LogRecord(type = TMS_CERT_TYPE, subType = TMS_CERT_UPDATE_SUB_TYPE, bizNo = "{{#updateReqVO.id}}",
            success = TMS_CERT_UPDATE_SUCCESS)
    public void updateCert(TmsCertSaveReqVO updateReqVO) {
        // 1.1 校验存在
        TmsCertDO cert = validateCertExists(updateReqVO.getId());
        // 1.2 校验归属对象、类型不变
        if (ObjUtil.notEqual(cert.getOwnerType(), updateReqVO.getOwnerType())
                || ObjUtil.notEqual(cert.getOwnerId(), updateReqVO.getOwnerId())
                || ObjUtil.notEqual(cert.getCertificateType(), updateReqVO.getCertificateType())) {
            throw exception(CERT_OWNER_CHANGE_FORBIDDEN);
        }
        // 1.3 校验数据
        TmsCertDO updateObj = buildSaveCert(updateReqVO);

        // 2. 更新证照
        certMapper.updateForSave(updateObj);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("cert", cert);
    }

    /**
     * 校验保存数据
     *
     * @param reqVO 保存信息
     * @return 证照
     */
    private TmsCertDO buildSaveCert(TmsCertSaveReqVO reqVO) {
        // 1. 校验类型与归属对象匹配
        TmsCertTypeEnum type = TmsCertTypeEnum.valueOfType(reqVO.getCertificateType());
        if (type == null || ObjUtil.notEqual(type.getOwnerType().getType(), reqVO.getOwnerType())) {
            throw exception(CERT_TYPE_NOT_MATCH);
        }
        validateOwner(type, reqVO.getOwnerId());
        // 2. 校验日期；到期日期为空，表示长期有效
        if (reqVO.getStartDate() != null && reqVO.getExpireDate() != null
                && reqVO.getStartDate().isAfter(reqVO.getExpireDate())) {
            throw exception(CERT_DATE_INVALID);
        }
        return BeanUtils.toBean(reqVO, TmsCertDO.class);
    }

    @VisibleForTesting
    void validateOwner(TmsCertTypeEnum type, Long ownerId) {
        switch (type.getOwnerType()) {
            case CARRIER:
                if (carrierService.getCarrier(ownerId) == null) {
                    throw exception(CARRIER_NOT_EXISTS);
                }
                return;
            case VEHICLE:
                TmsVehicleDO vehicle = vehicleService.getVehicle(ownerId);
                if (vehicle == null) {
                    throw exception(VEHICLE_NOT_EXISTS);
                }
                if (TmsVehicleCategoryEnum.TRAILER.getCategory().equals(vehicle.getVehicleCategory())
                        && (type == TmsCertTypeEnum.VEHICLE_COMPULSORY || type == TmsCertTypeEnum.VEHICLE_COMMERCIAL)) {
                    throw exception(CERT_TRAILER_INSURANCE_FORBIDDEN);
                }
                return;
            default:
                if (driverService.getDriver(ownerId) == null) {
                    throw exception(DRIVER_NOT_EXISTS);
                }
        }
    }

    @Override
    @LogRecord(type = TMS_CERT_TYPE, subType = TMS_CERT_DELETE_SUB_TYPE, bizNo = "{{#id}}",
            success = TMS_CERT_DELETE_SUCCESS)
    public void deleteCert(Long id) {
        // 1.1 校验存在
        TmsCertDO cert = validateCertExists(id);
        // 1.2 已过期的不能删除，避免变为 “未录入” 后绕过禁派
        if (TmsCertStateEnum.EXPIRED.getState().equals(getCertState(cert, LocalDate.now()))) {
            throw exception(CERT_DELETE_FAIL_EXPIRED);
        }

        // 2. 删除证照
        certMapper.deleteById(id);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("cert", cert);
    }

    @VisibleForTesting
    TmsCertDO validateCertExists(Long id) {
        TmsCertDO cert = certMapper.selectById(id);
        if (cert == null) {
            throw exception(CERT_NOT_EXISTS);
        }
        return cert;
    }

    @Override
    public void deleteCertListByOwner(Integer ownerType, Long ownerId) {
        certMapper.deleteListByOwner(ownerType, ownerId);
    }

    @Override
    public List<TmsCertDO> getCertList(Integer ownerType, Long ownerId) {
        return certMapper.selectListByOwner(ownerType, Collections.singleton(ownerId));
    }

    @Override
    public Integer getCertState(TmsCertDO cert, LocalDate checkDate) {
        // 情况一：长期有效
        if (cert.getExpireDate() == null) {
            return TmsCertStateEnum.NORMAL.getState();
        }
        // 情况二：按到期日期计算，到期当日仍有效
        if (cert.getExpireDate().isBefore(checkDate)) {
            return TmsCertStateEnum.EXPIRED.getState();
        }
        return cert.getExpireDate().isAfter(checkDate.plusDays(EXPIRING_DAYS))
                ? TmsCertStateEnum.NORMAL.getState() : TmsCertStateEnum.EXPIRING.getState();
    }

    @Override
    public Map<Long, TmsCertStateBO> getCertStateMap(TmsCertOwnerTypeEnum ownerType, Collection<Long> ownerIds,
                                                     Collection<Long> trailerIds, LocalDate checkDate) {
        if (CollUtil.isEmpty(ownerIds)) {
            return Collections.emptyMap();
        }
        // 1. 批量查询证照
        Map<Long, List<TmsCertDO>> certMap = convertMultiMap(
                certMapper.selectListByOwner(ownerType.getType(), ownerIds), TmsCertDO::getOwnerId);

        // 2. 逐个对象、逐个类型计算状态
        Map<Long, TmsCertStateBO> stateMap = new HashMap<>();
        for (Long ownerId : ownerIds) {
            Map<Integer, TmsCertDO> typeMap = convertMap(certMap.get(ownerId), TmsCertDO::getCertificateType);
            List<TmsCertStateBO.Item> items = convertList(
                    TmsCertTypeEnum.getCheckTypes(ownerType, CollUtil.contains(trailerIds, ownerId)),
                    type -> buildCertStateItem(type, typeMap.get(type.getType()), checkDate));
            stateMap.put(ownerId, buildCertState(items));
        }
        return stateMap;
    }

    private TmsCertStateBO.Item buildCertStateItem(TmsCertTypeEnum type, TmsCertDO cert, LocalDate checkDate) {
        TmsCertStateBO.Item item = new TmsCertStateBO.Item().setType(type);
        if (cert == null) {
            return item.setState(TmsCertStateEnum.MISSING.getState());
        }
        item.setState(getCertState(cert, checkDate)).setCertificateNo(cert.getCertificateNo())
                .setExpireDate(cert.getExpireDate());
        if (cert.getExpireDate() != null) {
            item.setRemainDays((int) ChronoUnit.DAYS.between(checkDate, cert.getExpireDate()));
        }
        return item;
    }

    /**
     * 汇总最严重的证照状态，优先级：已过期 > 未录入 > 临期 > 正常
     *
     * @param items 各类型证照的状态
     * @return 证照状态
     */
    private TmsCertStateBO buildCertState(List<TmsCertStateBO.Item> items) {
        TmsCertStateBO bo = new TmsCertStateBO().setItems(items);
        // 1. 已过期
        List<TmsCertStateBO.Item> expiredItems = filterList(items,
                item -> TmsCertStateEnum.EXPIRED.getState().equals(item.getState()));
        if (CollUtil.isNotEmpty(expiredItems)) {
            bo.setState(TmsCertStateEnum.EXPIRED.getState())
                    .setRemainDays(getMinValue(expiredItems, TmsCertStateBO.Item::getRemainDays));
            return bo;
        }
        // 2. 未录入；商业险为选填，未录入不提醒
        if (anyMatch(items, TmsCertServiceImpl::isMissingWarned)) {
            bo.setState(TmsCertStateEnum.MISSING.getState());
            return bo;
        }
        // 3. 临期
        List<TmsCertStateBO.Item> expiringItems = filterList(items,
                item -> TmsCertStateEnum.EXPIRING.getState().equals(item.getState()));
        if (CollUtil.isNotEmpty(expiringItems)) {
            bo.setState(TmsCertStateEnum.EXPIRING.getState())
                    .setRemainDays(getMinValue(expiringItems, TmsCertStateBO.Item::getRemainDays));
            return bo;
        }
        // 4. 正常
        bo.setState(TmsCertStateEnum.NORMAL.getState());
        return bo;
    }

    private static boolean isMissingWarned(TmsCertStateBO.Item item) {
        return TmsCertStateEnum.MISSING.getState().equals(item.getState())
                && item.getType() != TmsCertTypeEnum.VEHICLE_COMMERCIAL;
    }

    @Override
    public List<TmsCertExpireRespVO> getCertExpireList(TmsCertExpirePageReqVO reqVO) {
        LocalDate today = LocalDate.now();
        // 1. 查询各归属类型的预警
        List<TmsCertExpireRespVO> list = new ArrayList<>();
        for (TmsCertOwnerTypeEnum ownerType : TmsCertOwnerTypeEnum.values()) {
            if (reqVO.getOwnerType() != null && ObjUtil.notEqual(reqVO.getOwnerType(), ownerType.getType())) {
                continue;
            }
            list.addAll(buildCertExpireList(ownerType, reqVO, today));
        }
        // 2. 排序：已过期在前，其后按剩余天数升序，未录入在最后
        list.sort(Comparator.comparing(TmsCertExpireRespVO::getRemainDays,
                Comparator.nullsLast(Comparator.naturalOrder())));
        return list;
    }

    private List<TmsCertExpireRespVO> buildCertExpireList(TmsCertOwnerTypeEnum ownerType,
                                                          TmsCertExpirePageReqVO reqVO, LocalDate today) {
        // 1. 查询归属对象的名称；默认只包含启用的对象
        Integer status = Boolean.TRUE.equals(reqVO.getIncludeDisabled()) ? null : CommonStatusEnum.ENABLE.getStatus();
        Map<Long, String> ownerNames = new LinkedHashMap<>();
        Set<Long> trailerIds = new HashSet<>();
        switch (ownerType) {
            case CARRIER:
                carrierService.getSimpleCarrierList(status)
                        .forEach(carrier -> ownerNames.put(carrier.getId(), carrier.getName()));
                break;
            case VEHICLE:
                List<TmsVehicleDO> vehicles = vehicleService.getSimpleVehicleList(status, null, null, null);
                vehicles.forEach(vehicle -> ownerNames.put(vehicle.getId(), vehicle.getPlateNo()));
                trailerIds = convertSet(vehicles, TmsVehicleDO::getId, vehicle ->
                        TmsVehicleCategoryEnum.TRAILER.getCategory().equals(vehicle.getVehicleCategory()));
                break;
            default:
                driverService.getSimpleDriverList(status, null, null)
                        .forEach(driver -> ownerNames.put(driver.getId(), driver.getName()));
        }

        // 2. 计算明细
        Map<Long, TmsCertStateBO> stateMap = getCertStateMap(ownerType, ownerNames.keySet(), trailerIds, today);
        List<TmsCertExpireRespVO> list = new ArrayList<>();
        ownerNames.forEach((ownerId, ownerName) -> stateMap.get(ownerId).getItems().stream()
                .filter(item -> isExpireMatched(item, reqVO))
                .forEach(item -> list.add(new TmsCertExpireRespVO().setOwnerType(ownerType.getType())
                        .setOwnerId(ownerId).setOwnerName(ownerName).setCertificateType(item.getType().getType())
                        .setCertificateNo(item.getCertificateNo()).setExpireDate(item.getExpireDate())
                        .setState(item.getState())
                        .setRemainDays(item.getRemainDays()))));
        return list;
    }

    private boolean isExpireMatched(TmsCertStateBO.Item item, TmsCertExpirePageReqVO reqVO) {
        if (reqVO.getCertificateType() != null
                && ObjUtil.notEqual(reqVO.getCertificateType(), item.getType().getType())) {
            return false;
        }
        // 情况一：查询未录入；商业险为选填，不提醒
        if (TmsCertStateEnum.MISSING.getState().equals(reqVO.getState())) {
            return isMissingWarned(item);
        }
        // 情况二：查询已过期、临期；未指定状态时，两者都返回
        if (reqVO.getState() != null) {
            return ObjUtil.equal(item.getState(), reqVO.getState());
        }
        return ObjectUtils.equalsAny(item.getState(),
                TmsCertStateEnum.EXPIRED.getState(), TmsCertStateEnum.EXPIRING.getState());
    }

    @Override
    public PageResult<TmsCertExpireRespVO> getCertExpirePage(TmsCertExpirePageReqVO pageReqVO) {
        List<TmsCertExpireRespVO> list = getCertExpireList(pageReqVO);
        int fromIndex = Math.min(PageUtils.getStart(pageReqVO), list.size());
        int toIndex = Math.min(fromIndex + pageReqVO.getPageSize(), list.size());
        return new PageResult<>(new ArrayList<>(list.subList(fromIndex, toIndex)), (long) list.size());
    }

}

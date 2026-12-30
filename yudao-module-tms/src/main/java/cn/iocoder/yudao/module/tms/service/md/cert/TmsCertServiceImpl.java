package cn.iocoder.yudao.module.tms.service.md.cert;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.framework.common.util.object.PageUtils;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertDispatchCheckRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertExpirePageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertExpireRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.cert.TmsCertDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.dal.mysql.md.cert.TmsCertMapper;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertStateEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleTypeEnum;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.md.cert.bo.TmsCapacityStateRespBO;
import cn.iocoder.yudao.module.tms.service.md.cert.bo.TmsCertStateRespBO;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.tms.enums.LogRecordConstants.*;

/**
 * TMS 运力证照 Service 实现类
 *
 * 派车、改派、发车的唯一合规入口；证照过期一律禁派，未录入时仅提醒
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
        // 1.1 校验归属对象
        validateOwner(TmsCertTypeEnum.valueOfType(createReqVO.getCertificateType()), createReqVO.getOwnerId());
        // 1.2 校验同类型证照只保留一份
        validateCertTypeUnique(null, createReqVO.getOwnerType(), createReqVO.getOwnerId(),
                createReqVO.getCertificateType());

        // 2. 插入证照
        TmsCertDO cert = BeanUtils.toBean(createReqVO, TmsCertDO.class);
        certMapper.insert(cert);
        return cert.getId();
    }

    @Override
    @LogRecord(type = TMS_CERT_TYPE, subType = TMS_CERT_UPDATE_SUB_TYPE, bizNo = "{{#updateReqVO.id}}",
            success = TMS_CERT_UPDATE_SUCCESS)
    public void updateCert(TmsCertSaveReqVO updateReqVO) {
        // 1. 校验存在
        TmsCertDO cert = validateCertExists(updateReqVO.getId());

        // 2. 更新证照
        TmsCertDO updateObj = BeanUtils.toBean(updateReqVO, TmsCertDO.class)
                .setOwnerType(null).setOwnerId(null).setCertificateType(null); // 不更新归属对象、类型
        certMapper.updateForSave(updateObj);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("cert", cert);
    }

    /**
     * 校验归属对象存在，且可以录入该类型的证照
     *
     * @param type 证照类型
     * @param ownerId 归属对象编号
     */
    @VisibleForTesting
    void validateOwner(TmsCertTypeEnum type, Long ownerId) {
        switch (type.getOwnerType()) {
            case CARRIER:
                carrierService.validateCarrierExists(ownerId);
                return;
            case VEHICLE:
                TmsVehicleDO vehicle = vehicleService.validateVehicleExists(ownerId);
                if (TmsVehicleCategoryEnum.TRAILER.getCategory().equals(vehicle.getVehicleCategory())
                        && ObjectUtils.equalsAny(type,
                                TmsCertTypeEnum.VEHICLE_COMPULSORY, TmsCertTypeEnum.VEHICLE_COMMERCIAL)) {
                    throw exception(CERT_TRAILER_INSURANCE_FORBIDDEN);
                }
                return;
            default:
                driverService.validateDriverExists(ownerId);
        }
    }

    /**
     * 校验同一归属对象的同类型证照唯一
     *
     * @param id 编号，新增时为空
     * @param ownerType 归属类型
     * @param ownerId 归属对象编号
     * @param certificateType 证照类型
     */
    @VisibleForTesting
    void validateCertTypeUnique(Long id, Integer ownerType, Long ownerId, Integer certificateType) {
        if (anyMatch(getCertList(ownerType, ownerId), cert -> cert.getCertificateType().equals(certificateType)
                && ObjUtil.notEqual(cert.getId(), id))) {
            throw exception(CERT_TYPE_DUPLICATE);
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
    public Map<Long, TmsCertStateRespBO> getCertStateMap(TmsCertOwnerTypeEnum ownerType, Collection<Long> ownerIds,
                                                     Collection<Long> trailerIds, LocalDate checkDate) {
        if (CollUtil.isEmpty(ownerIds)) {
            return Collections.emptyMap();
        }
        // 1. 批量查询证照
        Map<Long, List<TmsCertDO>> certMap = convertMultiMap(
                certMapper.selectListByOwner(ownerType.getType(), ownerIds), TmsCertDO::getOwnerId);

        // 2. 逐个对象、逐个类型计算状态
        Map<Long, TmsCertStateRespBO> stateMap = new HashMap<>();
        for (Long ownerId : ownerIds) {
            Map<Integer, TmsCertDO> typeMap = convertMap(certMap.get(ownerId), TmsCertDO::getCertificateType);
            List<TmsCertStateRespBO.Item> items = convertList(
                    TmsCertTypeEnum.getCheckTypes(ownerType, CollUtil.contains(trailerIds, ownerId)),
                    type -> buildCertStateItem(type, typeMap.get(type.getType()), checkDate));
            stateMap.put(ownerId, buildCertState(items));
        }
        return stateMap;
    }

    private TmsCertStateRespBO.Item buildCertStateItem(TmsCertTypeEnum type, TmsCertDO cert, LocalDate checkDate) {
        TmsCertStateRespBO.Item item = new TmsCertStateRespBO.Item().setType(type);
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
    private TmsCertStateRespBO buildCertState(List<TmsCertStateRespBO.Item> items) {
        TmsCertStateRespBO bo = new TmsCertStateRespBO().setItems(items);
        // 1. 已过期
        List<TmsCertStateRespBO.Item> expiredItems = filterList(items,
                item -> TmsCertStateEnum.EXPIRED.getState().equals(item.getState()));
        if (CollUtil.isNotEmpty(expiredItems)) {
            bo.setState(TmsCertStateEnum.EXPIRED.getState())
                    .setRemainDays(getMinValue(expiredItems, TmsCertStateRespBO.Item::getRemainDays));
            return bo;
        }
        // 2. 未录入；商业险为选填，未录入不提醒
        if (anyMatch(items, TmsCertServiceImpl::isMissingWarned)) {
            bo.setState(TmsCertStateEnum.MISSING.getState());
            return bo;
        }
        // 3. 临期
        List<TmsCertStateRespBO.Item> expiringItems = filterList(items,
                item -> TmsCertStateEnum.EXPIRING.getState().equals(item.getState()));
        if (CollUtil.isNotEmpty(expiringItems)) {
            bo.setState(TmsCertStateEnum.EXPIRING.getState())
                    .setRemainDays(getMinValue(expiringItems, TmsCertStateRespBO.Item::getRemainDays));
            return bo;
        }
        // 4. 正常
        bo.setState(TmsCertStateEnum.NORMAL.getState());
        return bo;
    }

    private static boolean isMissingWarned(TmsCertStateRespBO.Item item) {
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
        Map<Long, TmsCertStateRespBO> stateMap = getCertStateMap(ownerType, ownerNames.keySet(), trailerIds, today);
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

    private boolean isExpireMatched(TmsCertStateRespBO.Item item, TmsCertExpirePageReqVO reqVO) {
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

    // ========== 运力合规检查 ==========

    @Override
    public TmsCertDispatchCheckRespVO checkCapacity(Long carrierId, Long vehicleId, Long trailerId, Long driverId,
                                                    LocalDate checkDate) {
        Set<String> blocks = new LinkedHashSet<>();
        Set<String> warns = new LinkedHashSet<>();
        // 1. 检查承运商
        if (carrierId != null) {
            TmsCarrierDO carrier = carrierService.getCarrier(carrierId);
            if (carrier == null) {
                blocks.add("承运商不存在");
            } else {
                appendCapacityState(getCarrierStateMap(Collections.singleton(carrier), checkDate).get(carrierId),
                        blocks, warns);
            }
        }
        // 2. 检查主车
        TmsVehicleDO vehicle = vehicleService.getVehicle(vehicleId);
        if (vehicle == null) {
            blocks.add("主车不存在");
        } else {
            checkCapacityVehicle(vehicle, carrierId, blocks);
            appendCapacityState(getVehicleStateMap(Collections.singleton(vehicle), checkDate).get(vehicleId),
                    blocks, warns);
        }
        // 3. 检查挂车
        checkCapacityTrailer(vehicle, trailerId, carrierId, checkDate, blocks, warns);
        // 4. 检查司机
        TmsDriverDO driver = driverService.getDriver(driverId);
        if (driver == null) {
            blocks.add("司机不存在");
        } else {
            if (ObjUtil.notEqual(driver.getCarrierId(), carrierId)) {
                blocks.add(StrUtil.format("司机【{}】的归属与所选承运商不一致", driver.getName()));
            }
            appendCapacityState(getDriverStateMap(Collections.singleton(driver), checkDate).get(driverId),
                    blocks, warns);
        }
        return new TmsCertDispatchCheckRespVO().setPass(blocks.isEmpty())
                .setBlocks(new ArrayList<>(blocks)).setWarns(new ArrayList<>(warns));
    }

    private void checkCapacityVehicle(TmsVehicleDO vehicle, Long carrierId, Set<String> blocks) {
        if (ObjUtil.notEqual(vehicle.getVehicleCategory(), TmsVehicleCategoryEnum.MAIN.getCategory())) {
            blocks.add(StrUtil.format("车辆【{}】是挂车，不能作为主车", vehicle.getPlateNo()));
        }
        if (ObjUtil.notEqual(vehicle.getCarrierId(), carrierId)) {
            blocks.add(StrUtil.format("主车【{}】的归属与所选承运商不一致", vehicle.getPlateNo()));
        }
    }

    private void checkCapacityTrailer(TmsVehicleDO vehicle, Long trailerId, Long carrierId, LocalDate checkDate,
                                      Set<String> blocks, Set<String> warns) {
        boolean tractor = vehicle != null && TmsVehicleTypeEnum.TRACTOR.getType().equals(vehicle.getVehicleType());
        // 情况一：没有挂车，牵引车必须选择挂车
        if (trailerId == null) {
            if (tractor) {
                blocks.add(StrUtil.format("牵引车【{}】需要选择挂车", vehicle.getPlateNo()));
            }
            return;
        }
        // 情况二：有挂车。允许承运商的主车搭配自有挂车
        TmsVehicleDO trailer = vehicleService.getVehicle(trailerId);
        if (trailer == null) {
            blocks.add("挂车不存在");
            return;
        }
        if (ObjUtil.notEqual(trailer.getVehicleCategory(), TmsVehicleCategoryEnum.TRAILER.getCategory())) {
            blocks.add(StrUtil.format("车辆【{}】是主车，不能作为挂车", trailer.getPlateNo()));
        }
        if (vehicle != null && !tractor) {
            blocks.add(StrUtil.format("主车【{}】不是牵引车，不能搭配挂车", vehicle.getPlateNo()));
        }
        if (trailer.getCarrierId() != null && ObjUtil.notEqual(trailer.getCarrierId(), carrierId)) {
            blocks.add(StrUtil.format("挂车【{}】的归属与所选承运商不一致", trailer.getPlateNo()));
        }
        appendCapacityState(getVehicleStateMap(Collections.singleton(trailer), checkDate).get(trailerId),
                blocks, warns);
    }

    private void appendCapacityState(TmsCapacityStateRespBO state, Set<String> blocks, Set<String> warns) {
        blocks.addAll(state.getBlocks());
        warns.addAll(state.getWarns());
    }

    @Override
    public Map<Long, TmsCapacityStateRespBO> getCarrierStateMap(Collection<TmsCarrierDO> carriers, LocalDate checkDate) {
        Map<Long, TmsCertStateRespBO> certStateMap = getCertStateMap(TmsCertOwnerTypeEnum.CARRIER,
                convertSet(carriers, TmsCarrierDO::getId), Collections.emptySet(), checkDate);
        return convertMap(carriers, TmsCarrierDO::getId, carrier -> buildCapacityState(
                "承运商【" + carrier.getName() + "】", carrier.getStatus(), certStateMap.get(carrier.getId())));
    }

    @Override
    public Map<Long, TmsCapacityStateRespBO> getVehicleStateMap(Collection<TmsVehicleDO> vehicles, LocalDate checkDate) {
        // 1. 计算车辆自身的证照状态
        Map<Long, TmsCertStateRespBO> certStateMap = getCertStateMap(TmsCertOwnerTypeEnum.VEHICLE,
                convertSet(vehicles, TmsVehicleDO::getId), convertSet(vehicles, TmsVehicleDO::getId,
                        vehicle -> TmsVehicleCategoryEnum.TRAILER.getCategory().equals(vehicle.getVehicleCategory())),
                checkDate);
        // 2. 合并承运商的可派状态
        Map<Long, TmsCapacityStateRespBO> carrierStateMap = getCarrierStateMapByIds(
                convertSet(vehicles, TmsVehicleDO::getCarrierId, vehicle -> vehicle.getCarrierId() != null), checkDate);
        return convertMap(vehicles, TmsVehicleDO::getId, vehicle -> {
            String label = (TmsVehicleCategoryEnum.TRAILER.getCategory().equals(vehicle.getVehicleCategory())
                    ? "挂车【" : "主车【") + vehicle.getPlateNo() + "】";
            return mergeCarrierState(buildCapacityState(label, vehicle.getStatus(), certStateMap.get(vehicle.getId())),
                    carrierStateMap.get(vehicle.getCarrierId()));
        });
    }

    @Override
    public Map<Long, TmsCapacityStateRespBO> getDriverStateMap(Collection<TmsDriverDO> drivers, LocalDate checkDate) {
        // 1. 计算司机自身的证照状态
        Map<Long, TmsCertStateRespBO> certStateMap = getCertStateMap(TmsCertOwnerTypeEnum.DRIVER,
                convertSet(drivers, TmsDriverDO::getId), Collections.emptySet(), checkDate);
        // 2. 合并承运商的可派状态
        Map<Long, TmsCapacityStateRespBO> carrierStateMap = getCarrierStateMapByIds(
                convertSet(drivers, TmsDriverDO::getCarrierId, driver -> driver.getCarrierId() != null), checkDate);
        return convertMap(drivers, TmsDriverDO::getId, driver -> mergeCarrierState(
                buildCapacityState("司机【" + driver.getName() + "】", driver.getStatus(),
                        certStateMap.get(driver.getId())),
                carrierStateMap.get(driver.getCarrierId())));
    }

    private Map<Long, TmsCapacityStateRespBO> getCarrierStateMapByIds(Set<Long> carrierIds, LocalDate checkDate) {
        return getCarrierStateMap(carrierService.getCarrierList(carrierIds), checkDate);
    }

    private TmsCapacityStateRespBO mergeCarrierState(TmsCapacityStateRespBO state, TmsCapacityStateRespBO carrierState) {
        if (carrierState != null) {
            state.getBlocks().addAll(carrierState.getBlocks());
            state.getWarns().addAll(carrierState.getWarns());
        }
        return state;
    }

    /**
     * 构建可派状态
     *
     * @param label 对象名称，用于原因说明
     * @param status 启用状态
     * @param certState 证照状态
     * @return 可派状态
     */
    private TmsCapacityStateRespBO buildCapacityState(String label, Integer status, TmsCertStateRespBO certState) {
        TmsCapacityStateRespBO state = new TmsCapacityStateRespBO().setCertState(certState.getState())
                .setCertRemainDays(certState.getRemainDays())
                .setBlocks(new ArrayList<>()).setWarns(new ArrayList<>());
        // 1. 停用禁派
        if (CommonStatusEnum.isDisable(status)) {
            state.getBlocks().add(label + "已停用");
        }
        // 2. 证照禁派或提醒
        for (TmsCertStateRespBO.Item item : certState.getItems()) {
            appendCertReason(state, label, item);
        }
        return state;
    }

    private void appendCertReason(TmsCapacityStateRespBO state, String label, TmsCertStateRespBO.Item item) {
        String name = label + "的" + item.getType().getName();
        // 情况一：已过期，一律禁派
        if (TmsCertStateEnum.EXPIRED.getState().equals(item.getState())) {
            state.getBlocks().add(StrUtil.format("{}已于 {} 到期", name, item.getExpireDate()));
            return;
        }
        // 情况二：临期，只提醒
        if (TmsCertStateEnum.EXPIRING.getState().equals(item.getState())) {
            state.getWarns().add(StrUtil.format("{}将于 {} 到期，剩余 {} 天", name, item.getExpireDate(),
                    item.getRemainDays()));
            return;
        }
        // 情况三：未录入，只提醒；商业险为选填，不提醒
        if (isMissingWarned(item)) {
            state.getWarns().add(name + "未录入");
        }
    }

}

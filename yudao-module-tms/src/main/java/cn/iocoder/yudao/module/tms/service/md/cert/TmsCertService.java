package cn.iocoder.yudao.module.tms.service.md.cert;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertDispatchCheckRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertExpirePageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertExpireRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.cert.TmsCertDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.service.md.cert.bo.TmsCapacityStateRespBO;
import cn.iocoder.yudao.module.tms.service.md.cert.bo.TmsCertStateRespBO;
import jakarta.validation.Valid;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * TMS 运力证照 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsCertService {

    /**
     * 临期天数
     */
    int EXPIRING_DAYS = 30;

    /**
     * 创建证照；同一对象的同类型证照只保留一份，续期时更新到期日期、附件
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createCert(@Valid TmsCertSaveReqVO createReqVO);

    /**
     * 更新证照，不更新归属对象和类型
     *
     * @param updateReqVO 更新信息
     */
    void updateCert(@Valid TmsCertSaveReqVO updateReqVO);

    /**
     * 删除证照，已过期的不能删除
     *
     * @param id 编号
     */
    void deleteCert(Long id);

    /**
     * 删除归属对象的全部证照
     *
     * @param ownerType 归属类型
     * @param ownerId 归属对象编号
     */
    void deleteCertListByOwner(Integer ownerType, Long ownerId);

    /**
     * 获得归属对象的证照列表
     *
     * @param ownerType 归属类型
     * @param ownerId 归属对象编号
     * @return 证照列表
     */
    List<TmsCertDO> getCertList(Integer ownerType, Long ownerId);

    /**
     * 计算单张证照的状态
     *
     * @param cert 证照
     * @param checkDate 检查日期
     * @return 证照状态，参见 TmsCertStateEnum 枚举
     */
    Integer getCertState(TmsCertDO cert, LocalDate checkDate);

    /**
     * 计算归属对象的证照状态
     *
     * @param ownerType 归属类型
     * @param ownerIds 归属对象编号数组
     * @param trailerIds 其中的挂车编号数组
     * @param checkDate 检查日期
     * @return 证照状态 Map，key 为归属对象编号
     */
    Map<Long, TmsCertStateRespBO> getCertStateMap(TmsCertOwnerTypeEnum ownerType, Collection<Long> ownerIds,
                                              Collection<Long> trailerIds, LocalDate checkDate);

    /**
     * 获得证照到期预警列表，已过期在前，其后按剩余天数升序
     *
     * @param reqVO 查询条件；状态为空时返回已过期、临期
     * @return 预警列表
     */
    List<TmsCertExpireRespVO> getCertExpireList(TmsCertExpirePageReqVO reqVO);

    /**
     * 获得证照到期预警分页
     *
     * @param pageReqVO 分页查询
     * @return 预警分页
     */
    PageResult<TmsCertExpireRespVO> getCertExpirePage(TmsCertExpirePageReqVO pageReqVO);

    // ========== 运力合规检查 ==========

    /**
     * 检查运力组合是否可派
     *
     * @param carrierId 承运商编号，自营为空
     * @param vehicleId 主车编号
     * @param trailerId 挂车编号，可为空
     * @param driverId 司机编号
     * @param checkDate 检查日期
     * @return 检查结果
     */
    TmsCertDispatchCheckRespVO checkCapacity(Long carrierId, Long vehicleId, Long trailerId, Long driverId,
                                             LocalDate checkDate);

    /**
     * 获得承运商的可派状态
     *
     * @param carriers 承运商列表
     * @param checkDate 检查日期
     * @return 可派状态 Map，key 为承运商编号
     */
    Map<Long, TmsCapacityStateRespBO> getCarrierStateMap(Collection<TmsCarrierDO> carriers, LocalDate checkDate);

    /**
     * 获得车辆的可派状态，外协车同时计入承运商
     *
     * @param vehicles 车辆列表
     * @param checkDate 检查日期
     * @return 可派状态 Map，key 为车辆编号
     */
    Map<Long, TmsCapacityStateRespBO> getVehicleStateMap(Collection<TmsVehicleDO> vehicles, LocalDate checkDate);

    /**
     * 获得司机的可派状态，外协司机同时计入承运商
     *
     * @param drivers 司机列表
     * @param checkDate 检查日期
     * @return 可派状态 Map，key 为司机编号
     */
    Map<Long, TmsCapacityStateRespBO> getDriverStateMap(Collection<TmsDriverDO> drivers, LocalDate checkDate);

}

package cn.iocoder.yudao.module.tms.dal.mysql.md.vehicle;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehiclePageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * TMS 车辆 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsVehicleMapper extends BaseMapperX<TmsVehicleDO> {

    default PageResult<TmsVehicleDO> selectPage(TmsVehiclePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<TmsVehicleDO>()
                .likeIfPresent(TmsVehicleDO::getPlateNo, reqVO.getPlateNo())
                .eqIfPresent(TmsVehicleDO::getVehicleCategory, reqVO.getVehicleCategory())
                .eqIfPresent(TmsVehicleDO::getOwnershipType, reqVO.getOwnershipType())
                .eqIfPresent(TmsVehicleDO::getCarrierId, reqVO.getCarrierId())
                .eqIfPresent(TmsVehicleDO::getVehicleType, reqVO.getVehicleType())
                .eqIfPresent(TmsVehicleDO::getStatus, reqVO.getStatus())
                .orderByDesc(TmsVehicleDO::getId));
    }

    default List<TmsVehicleDO> selectListByStatus(Integer status, Integer vehicleCategory, Integer ownershipType,
                                                  Long carrierId) {
        return selectList(new LambdaQueryWrapperX<TmsVehicleDO>()
                .eqIfPresent(TmsVehicleDO::getStatus, status)
                .eqIfPresent(TmsVehicleDO::getVehicleCategory, vehicleCategory)
                .eqIfPresent(TmsVehicleDO::getOwnershipType, ownershipType)
                .eqIfPresent(TmsVehicleDO::getCarrierId, carrierId)
                .orderByDesc(TmsVehicleDO::getId));
    }

    default TmsVehicleDO selectByPlateNo(String plateNo) {
        return selectOne(TmsVehicleDO::getPlateNo, plateNo);
    }

    default Long selectCountByDefaultTrailerId(Long trailerId) {
        return selectCount(TmsVehicleDO::getDefaultTrailerId, trailerId);
    }

    default List<TmsVehicleDO> selectListByCarrierIds(Collection<Long> carrierIds) {
        return selectList(TmsVehicleDO::getCarrierId, carrierIds);
    }

    default int updateForSave(TmsVehicleDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapperX<TmsVehicleDO>()
                .eq(TmsVehicleDO::getId, updateObj.getId())
                .setNullIfAbsent(updateObj, TmsVehicleDO::getCarrierId, TmsVehicleDO::getVehicleLength,
                        TmsVehicleDO::getLoadWeight, TmsVehicleDO::getLoadVolume, TmsVehicleDO::getGrossWeight,
                        TmsVehicleDO::getTractionWeight, TmsVehicleDO::getDefaultTrailerId, TmsVehicleDO::getVin,
                        TmsVehicleDO::getRemark));
    }

}

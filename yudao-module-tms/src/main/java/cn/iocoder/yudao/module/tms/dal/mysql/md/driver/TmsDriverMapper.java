package cn.iocoder.yudao.module.tms.dal.mysql.md.driver;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.enums.md.TmsDriverAccountStateEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * TMS 司机 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsDriverMapper extends BaseMapperX<TmsDriverDO> {

    /**
     * 未删除的司机账号绑定
     */
    String PARTY_USER_SQL = "SELECT 1 FROM tms_party_user pu WHERE pu.deleted = 0 AND pu.party_type = {0} "
            + "AND pu.party_id = tms_driver.id";

    default PageResult<TmsDriverDO> selectPage(TmsDriverPageReqVO reqVO) {
        Integer accountState = reqVO.getAccountState();
        return selectPage(reqVO, new LambdaQueryWrapperX<TmsDriverDO>()
                .likeIfPresent(TmsDriverDO::getName, reqVO.getName())
                .likeIfPresent(TmsDriverDO::getMobile, reqVO.getMobile())
                .eqIfPresent(TmsDriverDO::getOwnershipType, reqVO.getOwnershipType())
                .eqIfPresent(TmsDriverDO::getCarrierId, reqVO.getCarrierId())
                .eqIfPresent(TmsDriverDO::getLicenseType, reqVO.getLicenseType())
                .eqIfPresent(TmsDriverDO::getStatus, reqVO.getStatus())
                .notExists(ObjUtil.equal(accountState, TmsDriverAccountStateEnum.UNBOUND.getState()),
                        PARTY_USER_SQL, TmsPartyTypeEnum.DRIVER.getType())
                .exists(ObjUtil.equal(accountState, TmsDriverAccountStateEnum.ENABLED.getState()),
                        PARTY_USER_SQL + " AND pu.status = {1}", TmsPartyTypeEnum.DRIVER.getType(),
                        CommonStatusEnum.ENABLE.getStatus())
                .exists(ObjUtil.equal(accountState, TmsDriverAccountStateEnum.DISABLED.getState()),
                        PARTY_USER_SQL + " AND pu.status = {1}", TmsPartyTypeEnum.DRIVER.getType(),
                        CommonStatusEnum.DISABLE.getStatus())
                .orderByDesc(TmsDriverDO::getId));
    }

    default List<TmsDriverDO> selectListByStatus(Integer status, Integer ownershipType, Long carrierId) {
        return selectList(new LambdaQueryWrapperX<TmsDriverDO>()
                .eqIfPresent(TmsDriverDO::getStatus, status)
                .eqIfPresent(TmsDriverDO::getOwnershipType, ownershipType)
                .eqIfPresent(TmsDriverDO::getCarrierId, carrierId)
                .orderByDesc(TmsDriverDO::getId));
    }

    default TmsDriverDO selectByMobile(String mobile) {
        return selectOne(TmsDriverDO::getMobile, mobile);
    }

    default TmsDriverDO selectByIdCardNo(String idCardNo) {
        return selectOne(TmsDriverDO::getIdCardNo, idCardNo);
    }

    default Long selectCountByDefaultVehicleId(Long vehicleId) {
        return selectCount(TmsDriverDO::getDefaultVehicleId, vehicleId);
    }

    default List<TmsDriverDO> selectListByCarrierIds(Collection<Long> carrierIds) {
        return selectList(TmsDriverDO::getCarrierId, carrierIds);
    }

    default int updateForSave(TmsDriverDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapperX<TmsDriverDO>()
                .eq(TmsDriverDO::getId, updateObj.getId())
                .setNullIfAbsent(updateObj, TmsDriverDO::getIdCardNo, TmsDriverDO::getCarrierId,
                        TmsDriverDO::getDefaultVehicleId, TmsDriverDO::getRemark));
    }

}

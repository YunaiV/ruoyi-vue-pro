package cn.iocoder.yudao.module.tms.dal.mysql.md.driver;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.partyuser.TmsPartyUserDO;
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

    default PageResult<TmsDriverDO> selectPage(TmsDriverPageReqVO reqVO) {
        MPJLambdaWrapperX<TmsDriverDO> query = new MPJLambdaWrapperX<TmsDriverDO>()
                .selectAll(TmsDriverDO.class)
                .likeIfPresent(TmsDriverDO::getName, reqVO.getName())
                .likeIfPresent(TmsDriverDO::getMobile, reqVO.getMobile())
                .eqIfPresent(TmsDriverDO::getOwnershipType, reqVO.getOwnershipType())
                .eqIfPresent(TmsDriverDO::getCarrierId, reqVO.getCarrierId())
                .eqIfPresent(TmsDriverDO::getLicenseType, reqVO.getLicenseType())
                .eqIfPresent(TmsDriverDO::getStatus, reqVO.getStatus())
                .orderByDesc(TmsDriverDO::getId);
        // 拼接账号状态查询条件；一个司机最多绑定一个账号，连接后不会重复
        Integer accountState = reqVO.getAccountState();
        if (accountState != null) {
            query.leftJoin(TmsPartyUserDO.class, on -> on
                    .eq(TmsPartyUserDO::getPartyId, TmsDriverDO::getId)
                    .eq(TmsPartyUserDO::getPartyType, TmsPartyTypeEnum.DRIVER.getType()));
        }
        if (TmsDriverAccountStateEnum.UNBOUND.getState().equals(accountState)) {
            query.isNull(TmsPartyUserDO::getId);
        } else if (TmsDriverAccountStateEnum.ENABLED.getState().equals(accountState)) {
            query.eq(TmsPartyUserDO::getStatus, CommonStatusEnum.ENABLE.getStatus());
        } else if (TmsDriverAccountStateEnum.DISABLED.getState().equals(accountState)) {
            query.eq(TmsPartyUserDO::getStatus, CommonStatusEnum.DISABLE.getStatus());
        }
        return selectJoinPage(reqVO, TmsDriverDO.class, query);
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

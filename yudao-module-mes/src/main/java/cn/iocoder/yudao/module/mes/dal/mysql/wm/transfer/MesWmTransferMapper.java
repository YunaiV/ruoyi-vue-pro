package cn.iocoder.yudao.module.mes.dal.mysql.wm.transfer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.controller.admin.wm.transfer.vo.MesWmTransferPageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.transfer.MesWmTransferDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * MES 转移单 Mapper
 */
@Mapper
public interface MesWmTransferMapper extends BaseMapperX<MesWmTransferDO> {

    default PageResult<MesWmTransferDO> selectPage(MesWmTransferPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<MesWmTransferDO>()
                .likeIfPresent(MesWmTransferDO::getCode, reqVO.getCode())
                .likeIfPresent(MesWmTransferDO::getName, reqVO.getName())
                .eqIfPresent(MesWmTransferDO::getType, reqVO.getType())
                .eqIfPresent(MesWmTransferDO::getStatus, reqVO.getStatus())
                .orderByDesc(MesWmTransferDO::getId));
    }

    default MesWmTransferDO selectByCode(String code) {
        return selectOne(MesWmTransferDO::getCode, code);
    }

    default MesWmTransferDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(MesWmTransferDO::getId, id);
    }

    default List<MesWmTransferDO> selectListByIdsAndDeliveryFlagAndStatuses(Collection<Long> ids, Boolean deliveryFlag,
                                                                            Collection<Integer> statuses) {
        return selectList(new LambdaQueryWrapperX<MesWmTransferDO>()
                .in(MesWmTransferDO::getId, ids)
                .eq(MesWmTransferDO::getDeliveryFlag, deliveryFlag)
                .in(MesWmTransferDO::getStatus, statuses));
    }

}

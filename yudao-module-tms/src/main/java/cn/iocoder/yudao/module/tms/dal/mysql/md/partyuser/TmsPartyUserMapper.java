package cn.iocoder.yudao.module.tms.dal.mysql.md.partyuser;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.partyuser.TmsPartyUserDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * TMS 协同账号绑定 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsPartyUserMapper extends BaseMapperX<TmsPartyUserDO> {

    default List<TmsPartyUserDO> selectListByParty(Integer partyType, Collection<Long> partyIds) {
        return selectList(new LambdaQueryWrapperX<TmsPartyUserDO>()
                .eq(TmsPartyUserDO::getPartyType, partyType)
                .in(TmsPartyUserDO::getPartyId, partyIds)
                .orderByAsc(TmsPartyUserDO::getId));
    }

    default TmsPartyUserDO selectByUserId(Long userId) {
        return selectOne(TmsPartyUserDO::getUserId, userId);
    }

    default int deleteListByParty(Integer partyType, Long partyId) {
        return delete(new LambdaQueryWrapperX<TmsPartyUserDO>()
                .eq(TmsPartyUserDO::getPartyType, partyType)
                .eq(TmsPartyUserDO::getPartyId, partyId));
    }

}

package cn.iocoder.yudao.module.tms.dal.mysql.md.partyuser;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.partyuser.TmsPartyUserDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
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

    /**
     * 恢复已解绑的绑定关系，避免与唯一索引冲突
     *
     * @param bind 绑定信息
     * @param now 当前时间
     * @param updater 操作人
     * @return 影响行数
     */
    @Update("UPDATE tms_party_user SET deleted = 0, status = #{bind.status}, "
            + "remark = #{bind.remark}, create_time = #{now}, update_time = #{now}, updater = #{updater} "
            + "WHERE user_id = #{bind.userId} AND party_type = #{bind.partyType} "
            + "AND party_id = #{bind.partyId} AND deleted = 1")
    int updateDeletedToActive(@Param("bind") TmsPartyUserDO bind,
                              @Param("now") LocalDateTime now,
                              @Param("updater") String updater);

}

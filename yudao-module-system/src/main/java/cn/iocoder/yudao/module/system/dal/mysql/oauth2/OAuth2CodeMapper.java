package cn.iocoder.yudao.module.system.dal.mysql.oauth2;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.system.dal.dataobject.oauth2.OAuth2CodeDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * OAuth2 授权码 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface OAuth2CodeMapper extends BaseMapperX<OAuth2CodeDO> {

    default OAuth2CodeDO selectByCode(String code) {
        return selectOne(OAuth2CodeDO::getCode, code);
    }

    /**
     * 获得多个用户的授权码，用于批量撤销令牌
     *
     * 只查编号，其它字段为空：调用方只按编号删除记录
     *
     * @param userIds 用户编号集合
     * @param userType 用户类型
     * @return 只含编号的授权码列表
     */
    default List<OAuth2CodeDO> selectListByUserIdsAndUserType(Collection<Long> userIds, Integer userType) {
        return selectList(new LambdaQueryWrapperX<OAuth2CodeDO>()
                .select(OAuth2CodeDO::getId)
                .in(OAuth2CodeDO::getUserId, userIds)
                .eq(OAuth2CodeDO::getUserType, userType));
    }

}

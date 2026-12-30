package cn.iocoder.yudao.module.tms.dal.mysql.md.cert;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.cert.TmsCertDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * TMS 运力证照 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsCertMapper extends BaseMapperX<TmsCertDO> {

    default List<TmsCertDO> selectListByOwner(Integer ownerType, Collection<Long> ownerIds) {
        return selectList(new LambdaQueryWrapperX<TmsCertDO>()
                .eq(TmsCertDO::getOwnerType, ownerType)
                .in(TmsCertDO::getOwnerId, ownerIds)
                .orderByAsc(TmsCertDO::getCertificateType)
                .orderByDesc(TmsCertDO::getId));
    }

    default int updateForSave(TmsCertDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapperX<TmsCertDO>()
                .eq(TmsCertDO::getId, updateObj.getId())
                .setNullIfAbsent(updateObj, TmsCertDO::getCertificateNo, TmsCertDO::getIssuer,
                        TmsCertDO::getStartDate, TmsCertDO::getExpireDate, TmsCertDO::getFileUrls));
    }

    default int deleteListByOwner(Integer ownerType, Long ownerId) {
        return delete(new LambdaQueryWrapperX<TmsCertDO>()
                .eq(TmsCertDO::getOwnerType, ownerType)
                .eq(TmsCertDO::getOwnerId, ownerId));
    }

}

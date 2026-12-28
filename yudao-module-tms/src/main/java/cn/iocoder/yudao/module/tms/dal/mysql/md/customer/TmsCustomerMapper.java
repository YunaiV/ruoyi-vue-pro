package cn.iocoder.yudao.module.tms.dal.mysql.md.customer;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * TMS 货主 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsCustomerMapper extends BaseMapperX<TmsCustomerDO> {

    default PageResult<TmsCustomerDO> selectPage(TmsCustomerPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<TmsCustomerDO>()
                .likeIfPresent(TmsCustomerDO::getContactMobile, reqVO.getContactMobile())
                .eqIfPresent(TmsCustomerDO::getSettlementMethod, reqVO.getSettlementMethod())
                .eqIfPresent(TmsCustomerDO::getPrincipalUserId, reqVO.getPrincipalUserId())
                .eqIfPresent(TmsCustomerDO::getStatus, reqVO.getStatus())
                .and(StrUtil.isNotBlank(reqVO.getKeyword()), query -> query
                        .like(TmsCustomerDO::getName, reqVO.getKeyword())
                        .or().like(TmsCustomerDO::getShortName, reqVO.getKeyword())
                        .or().like(TmsCustomerDO::getCode, reqVO.getKeyword()))
                .orderByDesc(TmsCustomerDO::getId));
    }

    default List<TmsCustomerDO> selectListByStatusAndKeyword(Integer status, String keyword) {
        return selectList(new LambdaQueryWrapperX<TmsCustomerDO>()
                .eqIfPresent(TmsCustomerDO::getStatus, status)
                .and(StrUtil.isNotBlank(keyword), query -> query.like(TmsCustomerDO::getName, keyword)
                        .or().like(TmsCustomerDO::getShortName, keyword))
                .orderByDesc(TmsCustomerDO::getId));
    }

    default TmsCustomerDO selectByName(String name) {
        return selectOne(TmsCustomerDO::getName, name);
    }

    default TmsCustomerDO selectByCode(String code) {
        return selectOne(TmsCustomerDO::getCode, code);
    }

    default List<TmsCustomerDO> selectListByCodes(Collection<String> codes) {
        return selectList(TmsCustomerDO::getCode, codes);
    }

    default int updateForSave(TmsCustomerDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapperX<TmsCustomerDO>()
                .eq(TmsCustomerDO::getId, updateObj.getId())
                .setNullIfAbsent(updateObj, TmsCustomerDO::getShortName, TmsCustomerDO::getTaxNo,
                        TmsCustomerDO::getContactName, TmsCustomerDO::getContactMobile, TmsCustomerDO::getCreditLimit,
                        TmsCustomerDO::getPrincipalUserId, TmsCustomerDO::getRemark));
    }

}

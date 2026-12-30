package cn.iocoder.yudao.module.tms.dal.mysql.md.carrier;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * TMS 承运商 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsCarrierMapper extends BaseMapperX<TmsCarrierDO> {

    default PageResult<TmsCarrierDO> selectPage(TmsCarrierPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<TmsCarrierDO>()
                .eqIfPresent(TmsCarrierDO::getCarrierType, reqVO.getCarrierType())
                .likeIfPresent(TmsCarrierDO::getContactMobile, reqVO.getContactMobile())
                .eqIfPresent(TmsCarrierDO::getSettlementMethod, reqVO.getSettlementMethod())
                .eqIfPresent(TmsCarrierDO::getStatus, reqVO.getStatus())
                .and(StrUtil.isNotBlank(reqVO.getKeyword()), wrapper -> wrapper
                        .like(TmsCarrierDO::getName, reqVO.getKeyword())
                        .or().like(TmsCarrierDO::getCode, reqVO.getKeyword()))
                .orderByDesc(TmsCarrierDO::getId));
    }

    default List<TmsCarrierDO> selectListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<TmsCarrierDO>()
                .eqIfPresent(TmsCarrierDO::getStatus, status)
                .orderByDesc(TmsCarrierDO::getId));
    }

    default TmsCarrierDO selectByName(String name) {
        return selectOne(TmsCarrierDO::getName, name);
    }

    default TmsCarrierDO selectByCode(String code) {
        return selectOne(TmsCarrierDO::getCode, code);
    }

    default TmsCarrierDO selectByTaxNo(String taxNo) {
        return selectOne(TmsCarrierDO::getTaxNo, taxNo);
    }

    default int updateForSave(TmsCarrierDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapperX<TmsCarrierDO>()
                .eq(TmsCarrierDO::getId, updateObj.getId())
                .setNullIfAbsent(updateObj, TmsCarrierDO::getTaxNo, TmsCarrierDO::getBankAccountName,
                        TmsCarrierDO::getBankName, TmsCarrierDO::getBankAccount, TmsCarrierDO::getRemark));
    }

}

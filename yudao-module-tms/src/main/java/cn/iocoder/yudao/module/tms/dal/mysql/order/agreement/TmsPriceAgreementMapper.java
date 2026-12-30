package cn.iocoder.yudao.module.tms.dal.mysql.order.agreement;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceAgreementPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.agreement.TmsPriceAgreementDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

/**
 * TMS 价格协议 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsPriceAgreementMapper extends BaseMapperX<TmsPriceAgreementDO> {

    default PageResult<TmsPriceAgreementDO> selectPage(TmsPriceAgreementPageReqVO reqVO) {
        LocalDate[] effectiveDate = reqVO.getEffectiveDate();
        return selectPage(reqVO, new LambdaQueryWrapperX<TmsPriceAgreementDO>()
                .eqIfPresent(TmsPriceAgreementDO::getDirection, reqVO.getDirection())
                .likeIfPresent(TmsPriceAgreementDO::getNo, StrUtil.trim(reqVO.getNo()))
                .likeIfPresent(TmsPriceAgreementDO::getName, reqVO.getName())
                .eqIfPresent(TmsPriceAgreementDO::getPartnerId, reqVO.getPartnerId())
                .eqIfPresent(TmsPriceAgreementDO::getStatus, reqVO.getStatus())
                .geIfPresent(TmsPriceAgreementDO::getEffectiveEndDate, ArrayUtil.get(effectiveDate, 0))
                .leIfPresent(TmsPriceAgreementDO::getEffectiveStartDate, ArrayUtil.get(effectiveDate, 1))
                .orderByDesc(TmsPriceAgreementDO::getId));
    }

    default List<TmsPriceAgreementDO> selectListByPartnerAndStatus(Integer direction, Long partnerId, Integer status) {
        return selectList(new LambdaQueryWrapperX<TmsPriceAgreementDO>()
                .eq(TmsPriceAgreementDO::getDirection, direction)
                .eq(TmsPriceAgreementDO::getPartnerId, partnerId)
                .eq(TmsPriceAgreementDO::getStatus, status)
                .orderByAsc(TmsPriceAgreementDO::getId));
    }

    default Long selectCountByPartner(Integer direction, Long partnerId) {
        return selectCount(new LambdaQueryWrapperX<TmsPriceAgreementDO>()
                .eq(TmsPriceAgreementDO::getDirection, direction)
                .eq(TmsPriceAgreementDO::getPartnerId, partnerId));
    }

    default TmsPriceAgreementDO selectByNo(String no) {
        return selectOne(TmsPriceAgreementDO::getNo, no);
    }

    default int updateForSaveByIdAndStatus(TmsPriceAgreementDO updateObj, Integer status) {
        return update(updateObj, new LambdaUpdateWrapperX<TmsPriceAgreementDO>()
                .eq(TmsPriceAgreementDO::getId, updateObj.getId())
                .eq(TmsPriceAgreementDO::getStatus, status)
                .setNullIfAbsent(updateObj, TmsPriceAgreementDO::getRemark));
    }

    default int deleteByIdAndStatus(Long id, Integer status) {
        return delete(new LambdaQueryWrapperX<TmsPriceAgreementDO>()
                .eq(TmsPriceAgreementDO::getId, id)
                .eq(TmsPriceAgreementDO::getStatus, status));
    }

}

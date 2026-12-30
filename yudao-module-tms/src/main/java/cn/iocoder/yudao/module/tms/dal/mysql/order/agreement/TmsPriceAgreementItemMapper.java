package cn.iocoder.yudao.module.tms.dal.mysql.order.agreement;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.agreement.TmsPriceAgreementItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * TMS 价格协议明细 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsPriceAgreementItemMapper extends BaseMapperX<TmsPriceAgreementItemDO> {

    default List<TmsPriceAgreementItemDO> selectListByAgreementId(Long agreementId) {
        return selectList(new LambdaQueryWrapperX<TmsPriceAgreementItemDO>()
                .eq(TmsPriceAgreementItemDO::getAgreementId, agreementId)
                .orderByAsc(TmsPriceAgreementItemDO::getSort)
                .orderByAsc(TmsPriceAgreementItemDO::getId));
    }

    default int deleteListByAgreementId(Long agreementId) {
        return delete(TmsPriceAgreementItemDO::getAgreementId, agreementId);
    }

}

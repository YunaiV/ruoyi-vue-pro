package cn.iocoder.yudao.module.tms.dal.mysql.finance.payment;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.payment.TmsPaymentDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;

/**
 * TMS 收付款单 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsPaymentMapper extends BaseMapperX<TmsPaymentDO> {

    default PageResult<TmsPaymentDO> selectPage(TmsPaymentPageReqVO reqVO, Collection<Long> ids) {
        return selectPage(reqVO, new LambdaQueryWrapperX<TmsPaymentDO>()
                .inIfPresent(TmsPaymentDO::getId, ids)
                .eqIfPresent(TmsPaymentDO::getDirection, reqVO.getDirection())
                .eqIfPresent(TmsPaymentDO::getPartyType, reqVO.getPartyType())
                .eqIfPresent(TmsPaymentDO::getPartyId, reqVO.getPartyId())
                .likeIfPresent(TmsPaymentDO::getNo, reqVO.getNo())
                .likeIfPresent(TmsPaymentDO::getBankFlowNo, reqVO.getBankFlowNo())
                .eqIfPresent(TmsPaymentDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(TmsPaymentDO::getPaymentTime, reqVO.getPaymentTime())
                .orderByDesc(TmsPaymentDO::getId));
    }

    default TmsPaymentDO selectByNo(String no) {
        return selectOne(TmsPaymentDO::getNo, no);
    }

    default int updateByIdAndStatus(Long id, Integer status, TmsPaymentDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<TmsPaymentDO>()
                .eq(TmsPaymentDO::getId, id)
                .eq(TmsPaymentDO::getStatus, status));
    }

}

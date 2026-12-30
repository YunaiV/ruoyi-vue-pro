package cn.iocoder.yudao.module.tms.dal.mysql.transit.exception;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.exception.TmsExceptionDO;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionReportSourceEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;

/**
 * TMS 异常理赔 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsExceptionMapper extends BaseMapperX<TmsExceptionDO> {

    default PageResult<TmsExceptionDO> selectPage(TmsExceptionPageReqVO reqVO, Collection<Long> orderIds,
                                                  Collection<Long> tripIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<TmsExceptionDO>()
                .likeIfPresent(TmsExceptionDO::getNo, reqVO.getNo())
                .inIfPresent(TmsExceptionDO::getOrderId, orderIds)
                .inIfPresent(TmsExceptionDO::getTripId, tripIds)
                .eqIfPresent(TmsExceptionDO::getType, reqVO.getType())
                .eqIfPresent(TmsExceptionDO::getStatus, reqVO.getStatus())
                .eqIfPresent(TmsExceptionDO::getLiableType, reqVO.getLiableType())
                .eqIfPresent(TmsExceptionDO::getReportSource, reqVO.getReportSource())
                .betweenIfPresent(TmsExceptionDO::getOccurTime, reqVO.getOccurTime())
                .orderByDesc(TmsExceptionDO::getId));
    }

    default PageResult<TmsExceptionDO> selectPageByCreator(PageParam pageParam, String creator,
                                                           Collection<Integer> statuses) {
        return selectPage(pageParam, new LambdaQueryWrapperX<TmsExceptionDO>()
                .eq(TmsExceptionDO::getCreator, creator)
                .eq(TmsExceptionDO::getReportSource, TmsExceptionReportSourceEnum.DRIVER.getSource())
                .inIfPresent(TmsExceptionDO::getStatus, statuses)
                .orderByDesc(TmsExceptionDO::getId));
    }

    default TmsExceptionDO selectByNo(String no) {
        return selectOne(TmsExceptionDO::getNo, no);
    }

    default int updateByIdAndStatus(Long id, Integer status, TmsExceptionDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<TmsExceptionDO>()
                .eq(TmsExceptionDO::getId, id)
                .eq(TmsExceptionDO::getStatus, status));
    }

    default int updatePendingByIdAndStatus(Long id, Integer status) {
        TmsExceptionDO updateObj = new TmsExceptionDO().setStatus(TmsExceptionStatusEnum.PENDING.getStatus());
        return update(updateObj, new LambdaUpdateWrapper<TmsExceptionDO>()
                .eq(TmsExceptionDO::getId, id)
                .eq(TmsExceptionDO::getStatus, status)
                .set(TmsExceptionDO::getAuditUserId, null)
                .set(TmsExceptionDO::getAuditTime, null)
                .set(TmsExceptionDO::getAuditRemark, null));
    }

    default Long selectCountByStatus(Integer status) {
        return selectCount(TmsExceptionDO::getStatus, status);
    }

}

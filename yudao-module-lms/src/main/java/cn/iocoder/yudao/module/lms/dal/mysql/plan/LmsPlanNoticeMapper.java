package cn.iocoder.yudao.module.lms.dal.mysql.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice.LmsPlanNoticePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanNoticeDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * LMS 培训计划公告 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsPlanNoticeMapper extends BaseMapperX<LmsPlanNoticeDO> {

    default PageResult<LmsPlanNoticeDO> selectPage(LmsPlanNoticePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsPlanNoticeDO>()
                .eq(LmsPlanNoticeDO::getPlanId, reqVO.getPlanId())
                .likeIfPresent(LmsPlanNoticeDO::getTitle, reqVO.getTitle())
                .orderByDesc(LmsPlanNoticeDO::getTop)
                .orderByDesc(LmsPlanNoticeDO::getId));
    }

    default LmsPlanNoticeDO selectLatestByPlanId(Long planId) {
        return selectFirstOne(new LambdaQueryWrapperX<LmsPlanNoticeDO>()
                .eq(LmsPlanNoticeDO::getPlanId, planId)
                .orderByDesc(LmsPlanNoticeDO::getId));
    }

}

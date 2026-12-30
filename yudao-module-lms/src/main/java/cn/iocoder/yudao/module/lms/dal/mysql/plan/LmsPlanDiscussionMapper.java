package cn.iocoder.yudao.module.lms.dal.mysql.plan;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDiscussionDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

/**
 * LMS 培训计划讨论 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsPlanDiscussionMapper extends BaseMapperX<LmsPlanDiscussionDO> {

    default PageResult<LmsPlanDiscussionDO> selectTopicPage(LmsPlanDiscussionPageReqVO reqVO, Long parentId, Boolean hidden) {
        String keyword = reqVO.getKeyword();
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsPlanDiscussionDO>()
                .eq(LmsPlanDiscussionDO::getPlanId, reqVO.getPlanId())
                .eq(LmsPlanDiscussionDO::getParentId, parentId)
                .eqIfPresent(LmsPlanDiscussionDO::getHidden, hidden)
                .and(StrUtil.isNotBlank(keyword), w -> w.like(LmsPlanDiscussionDO::getTitle, keyword)
                        .or().like(LmsPlanDiscussionDO::getContent, keyword))
                .orderByDesc(LmsPlanDiscussionDO::getTop)
                .orderByDesc(LmsPlanDiscussionDO::getLastReplyTime)
                .orderByDesc(LmsPlanDiscussionDO::getId));
    }

    default List<LmsPlanDiscussionDO> selectReplyListByParentId(Long parentId, Boolean hidden) {
        return selectList(new LambdaQueryWrapperX<LmsPlanDiscussionDO>()
                .eq(LmsPlanDiscussionDO::getParentId, parentId)
                .eqIfPresent(LmsPlanDiscussionDO::getHidden, hidden)
                .orderByAsc(LmsPlanDiscussionDO::getId));
    }

    default int updateByIdAndHidden(Long id, Boolean hidden, LmsPlanDiscussionDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<LmsPlanDiscussionDO>()
                .eq(LmsPlanDiscussionDO::getId, id)
                .eq(LmsPlanDiscussionDO::getHidden, hidden));
    }

    default int updateReplyCountIncr(Long id, int incrCount, LocalDateTime lastReplyTime) {
        return update(null, new LambdaUpdateWrapper<LmsPlanDiscussionDO>()
                .setIncrBy(LmsPlanDiscussionDO::getReplyCount, incrCount)
                .set(LmsPlanDiscussionDO::getLastReplyTime, lastReplyTime)
                .eq(LmsPlanDiscussionDO::getId, id));
    }

    default Long selectCountByParentIdAndHidden(Long parentId, Boolean hidden) {
        return selectCount(new LambdaQueryWrapperX<LmsPlanDiscussionDO>()
                .eq(LmsPlanDiscussionDO::getParentId, parentId)
                .eq(LmsPlanDiscussionDO::getHidden, hidden));
    }

    default LocalDateTime selectLatestVisibleReplyTimeByParentId(Long parentId) {
        LmsPlanDiscussionDO reply = selectFirstOne(new LambdaQueryWrapperX<LmsPlanDiscussionDO>()
                .eq(LmsPlanDiscussionDO::getParentId, parentId)
                .eq(LmsPlanDiscussionDO::getHidden, false)
                .orderByDesc(LmsPlanDiscussionDO::getId));
        return reply == null ? null : reply.getCreateTime();
    }

    default int deleteByIdAndHidden(Long id, Boolean hidden) {
        return delete(new LambdaQueryWrapperX<LmsPlanDiscussionDO>()
                .eq(LmsPlanDiscussionDO::getId, id)
                .eq(LmsPlanDiscussionDO::getHidden, hidden));
    }

    default int deleteListByParentId(Long parentId) {
        return delete(LmsPlanDiscussionDO::getParentId, parentId);
    }

}

package cn.iocoder.yudao.module.survey.dal.mysql.answer;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerQueryBO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 问卷答卷 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface SurveyAnswerMapper extends BaseMapperX<SurveyAnswerDO> {

    /**
     * 遍历答卷时的单批数量
     */
    int BATCH_SIZE = 500;

    /**
     * 按提交标识查询答卷编号，用于提交时的幂等判断：断网重试会带上同一个提交标识，查到即视为已提交
     */
    default Long selectIdBySurveyIdAndClientAnswerId(Long surveyId, String clientAnswerId) {
        SurveyAnswerDO answer = selectOne(new LambdaQueryWrapperX<SurveyAnswerDO>()
                .select(SurveyAnswerDO::getId)
                .eq(SurveyAnswerDO::getSurveyId, surveyId)
                .eq(SurveyAnswerDO::getClientAnswerId, clientAnswerId));
        return answer != null ? answer.getId() : null;
    }

    default SurveyAnswerDO selectBySurveyIdAndClientAnswerIdAndUserId(Long surveyId, String clientAnswerId, Long userId) {
        return selectOne(SurveyAnswerDO::getSurveyId, surveyId,
                SurveyAnswerDO::getClientAnswerId, clientAnswerId, SurveyAnswerDO::getUserId, userId);
    }

    /**
     * 查询本人的答卷，只返回提交标识、提交时间、总分、状态
     */
    default List<SurveyAnswerDO> selectListBySurveyIdAndUserId(Long surveyId, Long userId) {
        LambdaQueryWrapperX<SurveyAnswerDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(SurveyAnswerDO::getClientAnswerId, SurveyAnswerDO::getEndTime,
                SurveyAnswerDO::getTotalScore, SurveyAnswerDO::getStatus);
        wrapper.eq(SurveyAnswerDO::getSurveyId, surveyId)
                .eq(SurveyAnswerDO::getUserId, userId)
                .orderByDesc(SurveyAnswerDO::getId);
        return selectList(wrapper);
    }

    /**
     * 查询被答卷引用的填报对象，只返回对象编号；包含作废的答卷，它们还可以恢复
     */
    default List<SurveyAnswerDO> selectTargetListBySurveyIdAndTargetIds(Long surveyId, Collection<Long> targetIds) {
        LambdaQueryWrapperX<SurveyAnswerDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(SurveyAnswerDO::getTargetId);
        wrapper.eq(SurveyAnswerDO::getSurveyId, surveyId)
                .in(SurveyAnswerDO::getTargetId, targetIds)
                .groupBy(SurveyAnswerDO::getTargetId);
        return selectList(wrapper);
    }

    /**
     * 统计 IP 的提交次数，用于计数键丢失后恢复
     *
     * @param beginTime 统计的开始时间，为空时统计全部
     */
    default Long selectCountBySurveyIdAndUserIp(Long surveyId, String userIp, LocalDateTime beginTime) {
        return selectCount(new LambdaQueryWrapperX<SurveyAnswerDO>()
                .eq(SurveyAnswerDO::getSurveyId, surveyId)
                .eq(SurveyAnswerDO::getUserIp, userIp)
                .geIfPresent(SurveyAnswerDO::getEndTime, beginTime));
    }

    /**
     * 按日统计用户可查看的有效答卷数量，返回 answer_date、answer_count 两列；没有答卷的日期不返回
     */
    default List<Map<String, Object>> selectCountMapsByDay(Long userId, LocalDateTime beginTime) {
        String day = SqlDialectUtils.castDate("t.end_time");
        return selectJoinMaps(new MPJLambdaWrapper<SurveyAnswerDO>()
                .select(day + " AS answer_date", "COUNT(*) AS answer_count")
                .innerJoin(SurveyDO.class, SurveyDO::getId, SurveyAnswerDO::getSurveyId)
                // 同一问卷下每个用户最多一条协作权限，左连接不会重复计数
                .leftJoin(SurveyPermissionDO.class, on -> on
                        .eq(SurveyPermissionDO::getSurveyId, SurveyAnswerDO::getSurveyId)
                        .eq(SurveyPermissionDO::getUserId, userId))
                .in(SurveyDO::getStatus, SurveyStatusEnum.ACTIVE_STATUSES)
                .eq(SurveyAnswerDO::getStatus, SurveyAnswerStatusEnum.VALID.getStatus())
                .ge(SurveyAnswerDO::getEndTime, beginTime)
                .and(w -> w.eq(SurveyDO::getOwnerId, userId).or().isNotNull(SurveyPermissionDO::getId))
                .groupBy(day));
    }

    /**
     * 按编号查询答卷，只返回 id、surveyId、status，供批量操作前鉴权与判断状态
     */
    default List<SurveyAnswerDO> selectSimpleListByIds(Collection<Long> ids) {
        return selectList(new LambdaQueryWrapperX<SurveyAnswerDO>()
                .select(SurveyAnswerDO::getId, SurveyAnswerDO::getSurveyId, SurveyAnswerDO::getStatus)
                .in(SurveyAnswerDO::getId, ids));
    }

    default Long selectCountBySurveyIdAndAnonymous(Long surveyId, Boolean anonymous) {
        return selectCount(new LambdaQueryWrapperX<SurveyAnswerDO>()
                .eq(SurveyAnswerDO::getSurveyId, surveyId)
                .eq(SurveyAnswerDO::getAnonymous, anonymous));
    }

    default Long selectCountByStatus(Long surveyId, Integer status, LocalDateTime beginTime) {
        return selectCount(new LambdaQueryWrapperX<SurveyAnswerDO>()
                .eq(SurveyAnswerDO::getSurveyId, surveyId)
                .eq(SurveyAnswerDO::getStatus, status)
                .geIfPresent(SurveyAnswerDO::getEndTime, beginTime));
    }

    /**
     * 分页查询答卷编号，只返回 id；大字段由调用方按编号另取，避免排序时带上答案 JSON
     */
    default PageResult<SurveyAnswerDO> selectIdPage(PageParam pageParam, SurveyAnswerQueryBO query) {
        return selectPage(pageParam, buildIdWrapper(query));
    }

    /**
     * 查询前 limit 份答卷的编号，只返回 id，顺序同分页
     */
    default List<SurveyAnswerDO> selectIdList(SurveyAnswerQueryBO query, Integer limit) {
        return selectListLimitN(buildIdWrapper(query), limit);
    }

    /**
     * 按编号倒序，分批查询答卷，用于统计与按题筛选
     *
     * @param excludeAnswers 是否不返回答案；答案是大字段，不需要时应排除
     * @param lastId 上一批的最小答卷编号，首批为空
     */
    default List<SurveyAnswerDO> selectBatchList(SurveyAnswerQueryBO query, boolean excludeAnswers,
                                                 Long lastId, Integer limit) {
        QueryWrapperX<SurveyAnswerDO> wrapper = buildQueryWrapper(query);
        if (excludeAnswers) {
            wrapper.select(SurveyAnswerDO.class, field -> ObjUtil.notEqual(field.getProperty(), "answers"));
        }
        wrapper.ltIfPresent("id", lastId).orderByDesc("id");
        return selectListLimitN(wrapper, limit);
    }

    /**
     * 分批遍历符合条件的完整答卷，参见 {@link #forEachBatch(SurveyAnswerQueryBO, boolean, Consumer)}
     */
    default void forEachBatch(SurveyAnswerQueryBO query, Consumer<List<SurveyAnswerDO>> consumer) {
        forEachBatch(query, false, consumer);
    }

    /**
     * 分批遍历符合条件的答卷，按编号倒序；避免一次加载全部答案导致内存溢出
     */
    default void forEachBatch(SurveyAnswerQueryBO query, boolean excludeAnswers,
                              Consumer<List<SurveyAnswerDO>> consumer) {
        Long lastId = null;
        while (true) {
            List<SurveyAnswerDO> answers = selectBatchList(query, excludeAnswers, lastId, BATCH_SIZE);
            if (CollUtil.isNotEmpty(answers)) {
                consumer.accept(answers);
            }
            if (answers.size() < BATCH_SIZE) {
                return;
            }
            lastId = CollUtil.getLast(answers).getId();
        }
    }

    /**
     * 查询列表顺序中的上一份答卷，只返回 id
     */
    default SurveyAnswerDO selectPrev(SurveyAnswerDO answer) {
        return CollUtil.getFirst(selectListLimitN(buildSiblingWrapper(answer, true), 1));
    }

    /**
     * 查询列表顺序中的下一份答卷，只返回 id
     */
    default SurveyAnswerDO selectNext(SurveyAnswerDO answer) {
        return CollUtil.getFirst(selectListLimitN(buildSiblingWrapper(answer, false), 1));
    }

    /**
     * 拼接查询条件；按题目筛选的条件由调用方在内存中匹配
     */
    static QueryWrapperX<SurveyAnswerDO> buildQueryWrapper(SurveyAnswerQueryBO query) {
        return new QueryWrapperX<SurveyAnswerDO>()
                .eq("survey_id", query.getSurveyId())
                .eqIfPresent("status", query.getStatus())
                .eqIfPresent("channel_code", query.getChannelCode())
                .geIfPresent("end_time", query.getBeginEndTime())
                .leIfPresent("end_time", query.getEndEndTime());
    }

    /**
     * 只查询编号，并拼接列表的排序；匿名问卷按提交日期倒序，同一天内按随机的提交标识排，不体现提交先后
     */
    static QueryWrapperX<SurveyAnswerDO> buildIdWrapper(SurveyAnswerQueryBO query) {
        QueryWrapperX<SurveyAnswerDO> wrapper = buildQueryWrapper(query);
        wrapper.select("id");
        if (Boolean.TRUE.equals(query.getAnonymous())) {
            wrapper.orderByDesc(SqlDialectUtils.castDate("end_time")).orderByDesc("client_answer_id");
        } else {
            wrapper.orderByDesc("id");
        }
        return wrapper;
    }

    /**
     * 拼接相邻答卷的条件，顺序和 {@link #buildIdWrapper(SurveyAnswerQueryBO)} 一致
     */
    static QueryWrapperX<SurveyAnswerDO> buildSiblingWrapper(SurveyAnswerDO answer, boolean prev) {
        QueryWrapperX<SurveyAnswerDO> wrapper = new QueryWrapperX<>();
        wrapper.select("id");
        wrapper.eq("survey_id", answer.getSurveyId());
        if (!Boolean.TRUE.equals(answer.getAnonymous())) {
            if (prev) {
                wrapper.gt("id", answer.getId()).orderByAsc("id");
            } else {
                wrapper.lt("id", answer.getId()).orderByDesc("id");
            }
            return wrapper;
        }
        LocalDateTime dayBegin = LocalDateTimeUtils.getDayBeginTime(answer.getEndTime());
        LocalDateTime nextDayBegin = dayBegin.plusDays(1);
        String day = SqlDialectUtils.castDate("end_time");
        if (prev) {
            wrapper.and(w -> w.ge("end_time", nextDayBegin)
                    .or(s -> s.ge("end_time", dayBegin).lt("end_time", nextDayBegin)
                            .gt("client_answer_id", answer.getClientAnswerId())));
            wrapper.orderByAsc(day).orderByAsc("client_answer_id");
        } else {
            wrapper.and(w -> w.lt("end_time", dayBegin)
                    .or(s -> s.ge("end_time", dayBegin).lt("end_time", nextDayBegin)
                            .lt("client_answer_id", answer.getClientAnswerId())));
            wrapper.orderByDesc(day).orderByDesc("client_answer_id");
        }
        return wrapper;
    }

    /**
     * 更新答卷状态与备注，备注为空时清空；状态已变化时影响 0 行
     */
    default int updateStatusByIdAndStatus(Long id, Integer status, Integer newStatus, String reviewRemark) {
        return update(new SurveyAnswerDO(), new LambdaUpdateWrapper<SurveyAnswerDO>()
                .set(SurveyAnswerDO::getStatus, newStatus)
                .set(SurveyAnswerDO::getReviewRemark, reviewRemark)
                .eq(SurveyAnswerDO::getId, id)
                .eq(SurveyAnswerDO::getStatus, status));
    }

    /**
     * 按状态删除答卷；状态已变化时影响 0 行
     */
    // TODO @AI：“按状态删除答卷；状态已变化时影响 0 行”这个应该不写注释吧。agents md 看看遗漏了？
    default int deleteByIdAndStatus(Long id, Integer status) {
        return delete(new LambdaQueryWrapperX<SurveyAnswerDO>()
                .eq(SurveyAnswerDO::getId, id)
                .eq(SurveyAnswerDO::getStatus, status));
    }

    default int deleteListBySurveyId(Long surveyId) {
        return delete(SurveyAnswerDO::getSurveyId, surveyId);
    }

}

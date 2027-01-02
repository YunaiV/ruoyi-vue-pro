package cn.iocoder.yudao.module.survey.dal.mysql.answer;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerAuditStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerFilterLogicEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerFilterOperatorEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveySystemKeyEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerFilterReqBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerQueryReqBO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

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
     * 查询内部员工最近一份有效答卷；允许多次填写时会有多份，取最新的一份
     */
    default SurveyAnswerDO selectLatestValidBySurveyIdAndUserId(Long surveyId, Long userId) {
        return selectFirstOne(new LambdaQueryWrapperX<SurveyAnswerDO>()
                .eq(SurveyAnswerDO::getSurveyId, surveyId)
                .eq(SurveyAnswerDO::getUserId, userId)
                .eq(SurveyAnswerDO::getStatus, SurveyAnswerStatusEnum.VALID.getStatus())
                .orderByDesc(SurveyAnswerDO::getId));
    }

    /**
     * 查询填报对象最近一份有效答卷；允许多次填写时会有多份，取最新的一份
     */
    default SurveyAnswerDO selectLatestValidBySurveyIdAndRespondentId(Long surveyId, Long respondentId) {
        return selectFirstOne(new LambdaQueryWrapperX<SurveyAnswerDO>()
                .eq(SurveyAnswerDO::getSurveyId, surveyId)
                .eq(SurveyAnswerDO::getRespondentId, respondentId)
                .eq(SurveyAnswerDO::getStatus, SurveyAnswerStatusEnum.VALID.getStatus())
                .orderByDesc(SurveyAnswerDO::getId));
    }

    /**
     * 查询被答卷引用的填报对象，只返回对象编号；包含作废与回收站中的答卷，它们还可以恢复
     */
    default List<SurveyAnswerDO> selectRespondentListBySurveyIdAndRespondentIds(Long surveyId,
                                                                                Collection<Long> respondentIds) {
        return selectJoinList(SurveyAnswerDO.class, new MPJLambdaWrapper<SurveyAnswerDO>()
                .select(SurveyAnswerDO::getRespondentId)
                .disableLogicDel()
                .eq(SurveyAnswerDO::getSurveyId, surveyId)
                .in(SurveyAnswerDO::getRespondentId, respondentIds)
                .groupBy(SurveyAnswerDO::getRespondentId));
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
     * 按渠道统计问卷的有效答卷数量；匿名答卷不对外展示渠道，不参与统计
     *
     * @return 数量 Map，Key 为渠道码；没有答卷的渠道不返回
     */
    default Map<String, Long> selectCountMapByChannelCode(Long surveyId) {
        List<Map<String, Object>> rows = selectJoinMaps(new MPJLambdaWrapper<SurveyAnswerDO>()
                .select(SurveyAnswerDO::getChannelCode)
                .selectCount(SurveyAnswerDO::getId, "answer_count")
                .eq(SurveyAnswerDO::getSurveyId, surveyId)
                .eq(SurveyAnswerDO::getStatus, SurveyAnswerStatusEnum.VALID.getStatus())
                .eq(SurveyAnswerDO::getAnonymous, false)
                .groupBy(SurveyAnswerDO::getChannelCode));
        return convertMap(rows, row -> MapUtil.getStr(row, "channel_code"), row -> MapUtil.getLong(row, "answer_count"));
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
    default PageResult<SurveyAnswerDO> selectIdPage(PageParam pageParam, SurveyAnswerQueryReqBO query) {
        return selectPage(pageParam, buildIdWrapper(query));
    }

    /**
     * 查询答卷编号列表，只返回 id，顺序同分页
     */
    default List<SurveyAnswerDO> selectIdList(SurveyAnswerQueryReqBO query) {
        return selectList(buildIdWrapper(query));
    }

    /**
     * 按编号倒序，分批查询答卷，用于统计与按题筛选
     *
     * @param excludeAnswers 是否不返回答案；答案是大字段，不需要时应排除
     * @param lastId 上一批的最小答卷编号，首批为空
     */
    default List<SurveyAnswerDO> selectBatchList(SurveyAnswerQueryReqBO query, boolean excludeAnswers,
                                                 Long lastId, Integer limit) {
        QueryWrapperX<SurveyAnswerDO> wrapper = buildQueryWrapper(query);
        if (excludeAnswers) {
            wrapper.select(SurveyAnswerDO.class, field -> ObjUtil.notEqual(field.getProperty(), "answers"));
        }
        wrapper.ltIfPresent("id", lastId).orderByDesc("id");
        return selectListLimitN(wrapper, limit);
    }

    /**
     * 分批遍历符合条件的完整答卷，参见 {@link #forEachBatch(SurveyAnswerQueryReqBO, boolean, Consumer)}
     */
    default void forEachBatch(SurveyAnswerQueryReqBO query, Consumer<List<SurveyAnswerDO>> consumer) {
        forEachBatch(query, false, consumer);
    }

    /**
     * 分批遍历符合条件的答卷，按编号倒序；避免一次加载全部答案导致内存溢出
     */
    default void forEachBatch(SurveyAnswerQueryReqBO query, boolean excludeAnswers,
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
     * 拼接查询条件；题目条件只用于缩小范围，参见 {@link #appendFilter(QueryWrapperX, SurveyAnswerFilterReqBO)}
     */
    static QueryWrapperX<SurveyAnswerDO> buildQueryWrapper(SurveyAnswerQueryReqBO query) {
        QueryWrapperX<SurveyAnswerDO> wrapper = new QueryWrapperX<SurveyAnswerDO>()
                .eq("survey_id", query.getSurveyId())
                .eqIfPresent("status", query.getStatus())
                .inIfPresent("status", query.getStatuses())
                .eqIfPresent("audit_status", query.getAuditStatus())
                .eqIfPresent("check_in_code", query.getCheckInCode())
                .eqIfPresent("channel_code", query.getChannelCode())
                .betweenIfPresent("end_time", query.getEndTime())
                .betweenIfPresent("update_time", query.getUpdateTime());
        if (query.getCheckedIn() != null) {
            wrapper.isNotNull(query.getCheckedIn(), "check_in_time").isNull(!query.getCheckedIn(), "check_in_time");
        }
        // 「或」的任一条件都可能命中，逐个拼接会漏掉答卷，全部交给内存匹配
        if (!SurveyAnswerFilterLogicEnum.isOr(query.getFilterLogic())) {
            CollUtil.emptyIfNull(query.getFilters()).forEach(filter -> appendFilter(wrapper, filter));
        }
        return wrapper;
    }

    /**
     * 拼接单个题目条件，由数据库先排除不可能符合的答卷
     *
     * 答案以 JSON 保存，题型、行列与数值大小无法用通用 SQL 精确比较，仍由调用方在内存中匹配。因此这里只能放宽，不能漏掉答卷
     */
    static void appendFilter(QueryWrapperX<SurveyAnswerDO> wrapper, SurveyAnswerFilterReqBO filter) {
        // 1. 未作答也满足的条件不能初筛，否则会漏掉没有该题答案的答卷
        SurveyAnswerFilterOperatorEnum operator = SurveyAnswerFilterOperatorEnum.of(filter.getOperator());
        if (operator.isMatchUnanswered()) {
            return;
        }
        // 2. 题目：答案中必须有该题；按文本、选项比较时，还必须包含比较值
        SurveySystemKeyEnum systemKey = SurveySystemKeyEnum.of(filter.getQuestionKey());
        if (systemKey == null) {
            wrapper.like("answers", "\"" + filter.getQuestionKey() + "\"");
            if (isValueLikeable(filter)) {
                wrapper.like("answers", filter.getValue());
            }
            return;
        }
        // 3. 系统键：匿名答卷不产出渠道、部门、设备，直接排除
        switch (systemKey) {
            case CHANNEL:
                wrapper.eq("anonymous", false).eqIfPresent("channel_code", filter.getValue());
                break;
            case DEPT:
                wrapper.eq("anonymous", false).eqIfPresent("dept_id", Convert.toLong(filter.getValue()));
                break;
            case DEVICE:
                wrapper.eq("anonymous", false);
                break;
            case DURATION:
                appendNumberFilter(wrapper, "duration", filter);
                break;
            case TOTAL:
            case DIM:
                // 等级与维度没有落库，只能确定答卷有总分
                wrapper.isNotNull("total_score");
                if (systemKey == SurveySystemKeyEnum.TOTAL && filter.getNumberValue() != null) {
                    appendNumberFilter(wrapper, "total_score", filter);
                }
                break;
            default:
                break;
        }
    }

    /**
     * 判断能否用比较值匹配答案 JSON：只支持「等于」「包含」文本，且比较值在 JSON 里不需要转义
     */
    static boolean isValueLikeable(SurveyAnswerFilterReqBO filter) {
        if (filter.getNumberValue() != null || !StrUtil.equalsAny(filter.getOperator(),
                SurveyAnswerFilterOperatorEnum.EQ.getOperator(), SurveyAnswerFilterOperatorEnum.LIKE.getOperator())) {
            return false;
        }
        // SQL Server 会把 [ 当作通配符，可能漏掉答卷；% 与 _ 只会放宽，不需要处理
        return !filter.getValue().contains("[")
                && JsonUtils.toJsonString(filter.getValue()).equals("\"" + filter.getValue() + "\"");
    }

    /**
     * 按数值列拼接比较条件
     */
    static void appendNumberFilter(QueryWrapperX<SurveyAnswerDO> wrapper, String column, SurveyAnswerFilterReqBO filter) {
        switch (SurveyAnswerFilterOperatorEnum.of(filter.getOperator())) {
            case EQ:
                wrapper.eq(column, filter.getNumberValue());
                break;
            case GT:
                wrapper.gt(column, filter.getNumberValue());
                break;
            case GTE:
                wrapper.ge(column, filter.getNumberValue());
                break;
            case LT:
                wrapper.lt(column, filter.getNumberValue());
                break;
            case LTE:
                wrapper.le(column, filter.getNumberValue());
                break;
            case BETWEEN:
                wrapper.between(column, filter.getNumberValue(), filter.getNumberValue2());
                break;
            case NOT_NULL:
                wrapper.isNotNull(column);
                break;
            default:
                // 其它操作符不初筛，由内存匹配
                break;
        }
    }

    /**
     * 只查询编号，并拼接列表的排序；匿名问卷按提交日期倒序，同一天内按随机的提交标识排，不体现提交先后
     */
    static QueryWrapperX<SurveyAnswerDO> buildIdWrapper(SurveyAnswerQueryReqBO query) {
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
     * 拼接相邻答卷的条件，顺序和 {@link #buildIdWrapper(SurveyAnswerQueryReqBO)} 一致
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

    default int updateStatusByIdAndStatus(Long id, Integer status, Integer newStatus, String reviewRemark) {
        return update(new SurveyAnswerDO(), new LambdaUpdateWrapper<SurveyAnswerDO>()
                .set(SurveyAnswerDO::getStatus, newStatus)
                .set(SurveyAnswerDO::getReviewRemark, reviewRemark)
                .eq(SurveyAnswerDO::getId, id)
                .eq(SurveyAnswerDO::getStatus, status));
    }

    /**
     * 更新审核状态与备注，状态已变化时影响 0 行；已核销的答卷不能改为不通过，同样影响 0 行
     */
    default int updateAuditStatusByIdAndStatus(Long id, Integer status, Integer auditStatus, String reviewRemark) {
        return update(new SurveyAnswerDO(), new LambdaUpdateWrapper<SurveyAnswerDO>()
                .set(SurveyAnswerDO::getAuditStatus, auditStatus)
                .set(SurveyAnswerDO::getReviewRemark, reviewRemark)
                .eq(SurveyAnswerDO::getId, id)
                .eq(SurveyAnswerDO::getStatus, status)
                .isNull(SurveyAnswerAuditStatusEnum.REJECTED.getStatus().equals(auditStatus), SurveyAnswerDO::getCheckInTime));
    }

    /**
     * 核销答卷，状态已变化、没有通过审核或已经核销时影响 0 行，避免并发时重复核销
     */
    default int updateCheckInTimeByIdAndStatus(Long id, Integer status, LocalDateTime checkInTime) {
        return update(new SurveyAnswerDO(), new LambdaUpdateWrapper<SurveyAnswerDO>()
                .set(SurveyAnswerDO::getCheckInTime, checkInTime)
                .eq(SurveyAnswerDO::getId, id)
                .eq(SurveyAnswerDO::getStatus, status)
                .in(SurveyAnswerDO::getAuditStatus, SurveyAnswerAuditStatusEnum.CHECK_IN_STATUSES)
                .isNull(SurveyAnswerDO::getCheckInTime));
    }

    default SurveyAnswerDO selectBySurveyIdAndCheckInCode(Long surveyId, String checkInCode) {
        return selectFirstOne(SurveyAnswerDO::getSurveyId, surveyId,
                SurveyAnswerDO::getCheckInCode, checkInCode);
    }

    /**
     * 统计使用该核销码的答卷数量；包含回收站中的答卷，它们还可以恢复
     */
    default Long selectCountBySurveyIdAndCheckInCode(Long surveyId, String checkInCode) {
        return selectJoinCount(new MPJLambdaWrapper<SurveyAnswerDO>()
                .disableLogicDel()
                .eq(SurveyAnswerDO::getSurveyId, surveyId)
                .eq(SurveyAnswerDO::getCheckInCode, checkInCode));
    }

    /**
     * 删除答卷，状态已变化时影响 0 行；逻辑删除不会自动填充更新时间，而回收站以它作为删除时间，因此改用更新
     */
    default int deleteByIdAndStatus(Long id, Integer status) {
        return update(new SurveyAnswerDO(), new LambdaUpdateWrapper<SurveyAnswerDO>()
                .set(SurveyAnswerDO::getDeleted, true)
                .eq(SurveyAnswerDO::getId, id)
                .eq(SurveyAnswerDO::getStatus, status));
    }

    default int deleteListBySurveyId(Long surveyId) {
        return delete(SurveyAnswerDO::getSurveyId, surveyId);
    }

    /**
     * 更新答卷，状态已变化时影响 0 行；空值不更新，重新进入待审核时除外，此时清空上次的审核备注
     */
    default int updateByIdAndStatus(SurveyAnswerDO updateObj, Integer status) {
        boolean pending = SurveyAnswerAuditStatusEnum.PENDING.getStatus().equals(updateObj.getAuditStatus());
        return update(updateObj, new LambdaUpdateWrapper<SurveyAnswerDO>()
                .set(pending, SurveyAnswerDO::getReviewRemark, null)
                .eq(SurveyAnswerDO::getId, updateObj.getId())
                .eq(SurveyAnswerDO::getStatus, status));
    }

    /**
     * 分页查询回收站的答卷编号，只返回 id；最近删除的排在最前
     *
     * 回收站即 deleted 为 true 的答卷，因此关闭自动拼接的逻辑删除条件；租户条件仍由拦截器拼接
     */
    default PageResult<SurveyAnswerDO> selectRecycleIdPage(PageParam pageParam, Long surveyId, Integer status,
                                                           LocalDateTime[] endTime) {
        return selectJoinPage(pageParam, SurveyAnswerDO.class, new MPJLambdaWrapperX<SurveyAnswerDO>()
                .eq(SurveyAnswerDO::getSurveyId, surveyId)
                .eq(SurveyAnswerDO::getDeleted, true)
                .eqIfPresent(SurveyAnswerDO::getStatus, status)
                .betweenIfPresent(SurveyAnswerDO::getEndTime, endTime)
                .orderByDesc(SurveyAnswerDO::getUpdateTime)
                .orderByDesc(SurveyAnswerDO::getId)
                .select(SurveyAnswerDO::getId)
                .disableLogicDel());
    }

    /**
     * 按编号查询回收站中的完整答卷，忽略不在回收站的编号
     */
    default List<SurveyAnswerDO> selectRecycleListByIds(Collection<Long> ids) {
        return selectJoinList(SurveyAnswerDO.class, new MPJLambdaWrapper<SurveyAnswerDO>()
                .selectAll(SurveyAnswerDO.class)
                .disableLogicDel()
                .in(SurveyAnswerDO::getId, ids)
                .eq(SurveyAnswerDO::getDeleted, true));
    }

    /**
     * 从回收站恢复答卷，不在回收站或状态不一致时影响 0 行；同时更新时间，数据同步 API 才能增量拉取到
     */
    @Update("UPDATE survey_answer SET deleted = 0, update_time = #{updateTime} WHERE id = #{id} AND status = #{status} AND deleted = 1")
    int restoreByIdAndStatus(@Param("id") Long id, @Param("status") Integer status,
                             @Param("updateTime") LocalDateTime updateTime);

    /**
     * 物理删除回收站中的答卷，不在回收站时影响 0 行
     */
    @Delete("DELETE FROM survey_answer WHERE id = #{id} AND deleted = 1")
    int deleteRecycledById(@Param("id") Long id);

}

package cn.iocoder.yudao.module.survey.dal.mysql.survey;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyPageReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyViewTypeEnum;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyPortalRespBO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 问卷主档 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface SurveyMapper extends BaseMapperX<SurveyDO> {

    default PageResult<SurveyDO> selectPage(SurveyPageReqVO reqVO, Collection<Long> groupIds,
                                            Long userId, boolean admin) {
        return selectJoinPage(reqVO, SurveyDO.class, buildQueryWrapper(reqVO, groupIds, userId, admin)
                .selectAll(SurveyDO.class)
                .eqIfPresent(SurveyDO::getStatus, reqVO.getStatus())
                .orderByDesc(SurveyDO::getId));
    }

    default Long selectCountByStatus(SurveyPageReqVO reqVO, Collection<Long> groupIds,
                                     Long userId, boolean admin, Integer status) {
        return selectJoinCount(buildQueryWrapper(reqVO, groupIds, userId, admin)
                .eq(SurveyDO::getStatus, status)
                .select("DISTINCT t.id")); // selectJoinCount 不支持 distinct()，在查询列中去重
    }

    static MPJLambdaWrapperX<SurveyDO> buildQueryWrapper(SurveyPageReqVO reqVO, Collection<Long> groupIds,
                                                         Long userId, boolean admin) {
        MPJLambdaWrapperX<SurveyDO> wrapper = new MPJLambdaWrapperX<SurveyDO>()
                .likeIfPresent(SurveyDO::getTitle, reqVO.getTitle())
                .betweenIfPresent(SurveyDO::getCreateTime, reqVO.getCreateTime());
        // TODO DONE @AI：这里有个 find inset 方法，不过当前分支没有，后续挪过来；；当前分支先用 MyBatisUtils.findInSet 拼接，待合并 Wrapper 的 findInSet 方法后替换
        if (StrUtil.isNotBlank(reqVO.getTag())) {
            wrapper.apply("(" + MyBatisUtils.findInSet("t.tags") + ")", reqVO.getTag());
        }
        // 分组
        if (SurveyPageReqVO.GROUP_ID_UNGROUPED.equals(reqVO.getGroupId())) {
            wrapper.isNull(SurveyDO::getGroupId);
        } else if (CollUtil.isNotEmpty(groupIds)) {
            wrapper.in(SurveyDO::getGroupId, groupIds);
        } else if (reqVO.getGroupId() != null) {
            // 分组不存在时查无结果，不能退化为查询全部
            wrapper.apply("1 = 0");
        }
        // 回收站
        Integer viewType = reqVO.getViewType();
        if (SurveyViewTypeEnum.RECYCLE.getType().equals(viewType)) {
            wrapper.eq(SurveyDO::getStatus, SurveyStatusEnum.RECYCLED.getStatus());
            wrapper.eq(!admin, SurveyDO::getOwnerId, userId);
            return wrapper;
        }
        wrapper.in(SurveyDO::getStatus, SurveyStatusEnum.ACTIVE_STATUSES);
        // 可见范围
        if (SurveyViewTypeEnum.OWNED.getType().equals(viewType)) {
            wrapper.eq(SurveyDO::getOwnerId, userId);
        } else if (SurveyViewTypeEnum.COLLABORATED.getType().equals(viewType)) {
            leftJoinPermission(wrapper, userId);
            wrapper.ne(SurveyDO::getOwnerId, userId).isNotNull(SurveyPermissionDO::getId);
        } else {
            appendVisible(wrapper, userId, admin);
        }
        return wrapper;
    }

    /**
     * 追加可见范围：管理员不限制，其余为负责人或协作者
     */
    static void appendVisible(MPJLambdaWrapperX<SurveyDO> wrapper, Long userId, boolean admin) {
        if (admin) {
            return;
        }
        leftJoinPermission(wrapper, userId);
        wrapper.and(w -> w.eq(SurveyDO::getOwnerId, userId).or().isNotNull(SurveyPermissionDO::getId));
    }

    /**
     * 关联用户的协作记录；并发添加时可能存在重复的协作记录，因此对结果去重
     */
    static void leftJoinPermission(MPJLambdaWrapperX<SurveyDO> wrapper, Long userId) {
        wrapper.distinct().leftJoin(SurveyPermissionDO.class, on -> on
                .eq(SurveyPermissionDO::getSurveyId, SurveyDO::getId)
                .eq(SurveyPermissionDO::getUserId, userId));
    }

    default SurveyDO selectByCode(String code) {
        return selectFirstOne(new LambdaQueryWrapperX<SurveyDO>()
                .eq(SurveyDO::getCode, code)
                .orderByDesc(SurveyDO::getId));
    }

    /**
     * 查询用户最近更新的问卷：负责或协作
     */
    default List<SurveyDO> selectRecentList(Long userId, Integer status, int limit) {
        MPJLambdaWrapperX<SurveyDO> wrapper = new MPJLambdaWrapperX<SurveyDO>()
                .selectAll(SurveyDO.class)
                .eqIfPresent(SurveyDO::getStatus, status)
                .in(SurveyDO::getStatus, SurveyStatusEnum.ACTIVE_STATUSES);
        appendVisible(wrapper, userId, false);
        wrapper.orderByDesc(SurveyDO::getUpdateTime).orderByDesc(SurveyDO::getId);
        return selectJoinPage(MyBatisUtils.<SurveyDO>buildPage(0, limit, false), SurveyDO.class, wrapper).getRecords();
    }

    /**
     * 统计首页的问卷数量：负责或协作
     */
    default Long selectCountByVisible(Long userId, boolean admin, Integer status) {
        MPJLambdaWrapperX<SurveyDO> wrapper = new MPJLambdaWrapperX<SurveyDO>()
                .eqIfPresent(SurveyDO::getStatus, status)
                .in(SurveyDO::getStatus, SurveyStatusEnum.ACTIVE_STATUSES);
        appendVisible(wrapper, userId, admin);
        return selectJoinCount(wrapper.select("DISTINCT t.id")); // selectJoinCount 不支持 distinct()，在查询列中去重
    }

    /**
     * 按分组统计问卷数量，不含未分组与回收站中的问卷
     *
     * @return 数量 Map，Key 为分组编号
     */
    default Map<Long, Integer> selectSurveyCountMapByGroupId() {
        List<Map<String, Object>> rows = selectJoinMaps(new MPJLambdaWrapper<SurveyDO>()
                .select(SurveyDO::getGroupId)
                .selectCount(SurveyDO::getId, "survey_count")
                .isNotNull(SurveyDO::getGroupId)
                .in(SurveyDO::getStatus, SurveyStatusEnum.ACTIVE_STATUSES)
                .groupBy(SurveyDO::getGroupId));
        return convertMap(rows, row -> MapUtil.getLong(row, "group_id"), row -> MapUtil.getInt(row, "survey_count"));
    }

    /**
     * 查询存在答卷的问卷编号，包含作废与已删除的答卷
     */
    default List<Long> selectIdListHasAnswer(Collection<Long> ids) {
        return selectJoinList(Long.class, new MPJLambdaWrapper<SurveyDO>()
                .distinct()
                .select(SurveyDO::getId)
                .innerJoin(SurveyAnswerDO.class, SurveyAnswerDO::getSurveyId, SurveyDO::getId)
                .disableSubLogicDel() // 已删除的答卷也算
                .in(SurveyDO::getId, ids));
    }

    /**
     * 统计用户负责或协作的问卷的回收总量，不含回收站中的问卷
     *
     * @param userId 用户编号
     * @param collaboratedSurveyIds 用户协作的问卷编号；为空时只统计负责的问卷
     * @return 回收总量
     */
    default Long selectAnswerCountSum(Long userId, Collection<Long> collaboratedSurveyIds) {
        List<Object> sums = selectObjs(new QueryWrapper<SurveyDO>().select("COALESCE(SUM(answer_count), 0)").lambda()
                .in(SurveyDO::getStatus, SurveyStatusEnum.ACTIVE_STATUSES)
                .and(w -> w.eq(SurveyDO::getOwnerId, userId)
                        .or(CollUtil.isNotEmpty(collaboratedSurveyIds), o -> o.in(SurveyDO::getId, collaboratedSurveyIds))));
        return Convert.toLong(CollUtil.getFirst(sums), 0L);
    }

    /**
     * 分页查询员工待填的内部问卷，临期优先
     */
    default PageResult<SurveyPortalRespBO> selectTodoPage(PageParam pageParam, Long userId, LocalDateTime now) {
        return selectJoinPage(pageParam, SurveyPortalRespBO.class, buildPortalWrapper()
                .leftJoin(SurveyRespondentDO.class, on -> on
                        .eq(SurveyRespondentDO::getSurveyId, SurveyDO::getId)
                        .eq(SurveyRespondentDO::getUserId, userId))
                .eq(SurveyDO::getStatus, SurveyStatusEnum.COLLECTING.getStatus())
                .eq(SurveyDO::getAccessMode, SurveyAccessModeEnum.PRIVATE.getMode())
                // 投放给全体员工，或指定了该员工
                .and(w -> w.eq(SurveyDO::getRespondentScope, SurveyRespondentScopeEnum.ALL.getScope())
                        .or(o -> o.eq(SurveyDO::getRespondentScope, SurveyRespondentScopeEnum.SPECIFIED.getScope())
                                .eq(SurveyRespondentDO::getSource, SurveyRespondentSourceEnum.ASSIGNED.getSource())))
                // 在收集时间内
                .and(w -> w.isNull(SurveyDO::getStartTime).or().le(SurveyDO::getStartTime, now))
                .and(w -> w.isNull(SurveyDO::getEndTime).or().gt(SurveyDO::getEndTime, now))
                // 未达到每人限填次数；没有填报对象时，表示尚未提交
                .and(w -> w.isNull(SurveyDO::getPerRespondentLimit).or().isNull(SurveyRespondentDO::getSubmitCount)
                        .or().lt(SurveyRespondentDO::getSubmitCount, SurveyDO::getPerRespondentLimit))
                // 未达到回收上限
                .and(w -> w.eq(SurveyDO::getMaxAnswerCount, 0)
                        .or().lt(SurveyDO::getAnswerCount, SurveyDO::getMaxAnswerCount))
                // 长期有效的排在最后
                .orderByAsc("CASE WHEN t.end_time IS NULL THEN 1 ELSE 0 END")
                .orderByAsc(SurveyDO::getEndTime)
                .orderByDesc(SurveyDO::getId));
    }

    /**
     * 分页查询员工已填的内部问卷
     */
    default PageResult<SurveyPortalRespBO> selectDonePage(PageParam pageParam, Long userId) {
        return selectJoinPage(pageParam, SurveyPortalRespBO.class, buildPortalWrapper()
                .innerJoin(SurveyRespondentDO.class, on -> on
                        .eq(SurveyRespondentDO::getSurveyId, SurveyDO::getId)
                        .eq(SurveyRespondentDO::getUserId, userId))
                .in(SurveyDO::getStatus, Arrays.asList(
                        SurveyStatusEnum.COLLECTING.getStatus(), SurveyStatusEnum.PAUSED.getStatus()))
                .gt(SurveyRespondentDO::getSubmitCount, 0)
                .orderByDesc(SurveyDO::getId));
    }

    /**
     * 构建员工问卷列表的查询列，由调用方关联 {@link SurveyRespondentDO}；标题取当前发布版本，缺少发布版本的旧问卷取主档标题
     */
    static MPJLambdaWrapper<SurveyDO> buildPortalWrapper() {
        return new MPJLambdaWrapper<SurveyDO>()
                .selectAs(SurveyDO::getId, SurveyPortalRespBO::getSurveyId)
                .selectFunc("COALESCE(%s, %s)", arg -> arg.accept(SurveyVersionDO::getTitle, SurveyDO::getTitle),
                        SurveyPortalRespBO::getTitle)
                .select(SurveyDO::getAnonymous, SurveyDO::getStatus, SurveyDO::getAccessMode,
                        SurveyDO::getRespondentScope, SurveyDO::getStartTime, SurveyDO::getEndTime, SurveyDO::getPerRespondentLimit,
                        SurveyDO::getMaxAnswerCount, SurveyDO::getAnswerCount)
                .selectFunc("COALESCE(%s, 0)", arg -> arg.accept(SurveyRespondentDO::getSubmitCount),
                        SurveyPortalRespBO::getSubmitCount)
                .select(SurveyRespondentDO::getLastSubmitTime, SurveyRespondentDO::getSource)
                .leftJoin(SurveyVersionDO.class, on -> on
                        .eq(SurveyVersionDO::getSurveyId, SurveyDO::getId)
                        .eq(SurveyVersionDO::getVersion, SurveyDO::getVersion));
    }

    default int updateByIdAndOwnerId(Long id, Long ownerId, SurveyDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<SurveyDO>()
                .eq(SurveyDO::getId, id)
                .eq(SurveyDO::getOwnerId, ownerId)
                .in(SurveyDO::getStatus, SurveyStatusEnum.ACTIVE_STATUSES));
    }

    default int updateByIdAndVersionAndStatus(Long id, Integer version, Integer status, SurveyDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<SurveyDO>()
                .eq(SurveyDO::getId, id)
                .eq(version != null, SurveyDO::getVersion, version)
                .isNull(version == null, SurveyDO::getVersion) // 尚未发布
                .eq(SurveyDO::getStatus, status));
    }

    /**
     * 更新草稿，并将修订号加 1；修订号已变化时影响 0 行
     */
    default int updateByIdAndDraftRevision(Long id, Integer draftRevision, SurveyDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<SurveyDO>()
                .setIncrBy(SurveyDO::getDraftRevision, 1)
                .eq(SurveyDO::getId, id)
                .eq(SurveyDO::getDraftRevision, draftRevision));
    }

    /**
     * 发布前校验草稿未变化；修订号的值不变，通过更新锁定问卷行，发布完成前草稿不能再被修改
     */
    default int updateDraftRevisionCheck(Long id, Integer draftRevision) {
        return update(new LambdaUpdateWrapper<SurveyDO>()
                .set(SurveyDO::getDraftRevision, draftRevision)
                .eq(SurveyDO::getId, id)
                .eq(SurveyDO::getDraftRevision, draftRevision));
    }

    /**
     * 锁定问卷行；修订号的值不变，通过更新加锁，使同一问卷的并发修改依次执行
     *
     * 须作为事务内的第一条 SQL：可重复读隔离级别下，加锁之后的首次查询才能读到其它事务已提交的最新数据
     */
    default int lockById(Long id) {
        return update(new LambdaUpdateWrapper<SurveyDO>()
                .setSql("draft_revision = draft_revision")
                .eq(SurveyDO::getId, id));
    }

    default int updateGroupIdByIds(Collection<Long> ids, Long groupId) {
        return update(new LambdaUpdateWrapper<SurveyDO>()
                .set(SurveyDO::getGroupId, groupId, JDBC_TYPE_BIGINT)
                .in(SurveyDO::getId, ids));
    }

    default int updateListGroupIdNullByGroupId(Long groupId) {
        return update(new LambdaUpdateWrapper<SurveyDO>()
                .set(SurveyDO::getGroupId, null, JDBC_TYPE_BIGINT)
                .eq(SurveyDO::getGroupId, groupId));
    }

    /**
     * 有效提交：总量加 1；问卷已停止收集、匿名口径变化或总量已满时影响 0 行
     */
    default int updateAnswerCountIncr(Long id, Boolean anonymous) {
        return update(buildCollectingWrapper(id, anonymous)
                .setIncrBy(SurveyDO::getAnswerCount, 1)
                .apply("(max_answer_count = 0 OR answer_count < max_answer_count)"));
    }

    /**
     * 甄别淘汰：不增加总量，只校验问卷仍在收集且匿名口径一致
     *
     * 状态的值不变，通过更新锁定问卷行，使同一问卷的并发提交依次判重
     */
    default int updateCollectStatusCheck(Long id, Boolean anonymous) {
        return update(buildCollectingWrapper(id, anonymous)
                .set(SurveyDO::getStatus, SurveyStatusEnum.COLLECTING.getStatus()));
    }

    /**
     * 构建收集中且匿名口径一致的更新条件
     */
    static LambdaUpdateWrapper<SurveyDO> buildCollectingWrapper(Long id, Boolean anonymous) {
        return new LambdaUpdateWrapper<SurveyDO>()
                .eq(SurveyDO::getId, id)
                .eq(SurveyDO::getStatus, SurveyStatusEnum.COLLECTING.getStatus())
                .eq(SurveyDO::getAnonymous, anonymous);
    }

    default int updateAnswerCountForRestore(Long id) {
        return update(new LambdaUpdateWrapper<SurveyDO>()
                .setIncrBy(SurveyDO::getAnswerCount, 1)
                .eq(SurveyDO::getId, id)
                .apply("(max_answer_count = 0 OR answer_count < max_answer_count)"));
    }

    default int updateAnswerCountDecr(Long id) {
        return update(new LambdaUpdateWrapper<SurveyDO>()
                .setDecrBy(SurveyDO::getAnswerCount, 1)
                .eq(SurveyDO::getId, id)
                .gt(SurveyDO::getAnswerCount, 0));
    }

    default int updateViewCountIncr(Long id) {
        return update(new LambdaUpdateWrapper<SurveyDO>()
                .setIncrBy(SurveyDO::getViewCount, 1)
                .eq(SurveyDO::getId, id));
    }

    /**
     * 更新收集设置及其独立字段，均以传入的问卷为准，空值会被清空
     */
    default int updateCollectById(SurveyDO survey) {
        return update(new SurveyDO().setCollect(survey.getCollect()), new LambdaUpdateWrapper<SurveyDO>()
                .set(SurveyDO::getAccessMode, survey.getAccessMode())
                .set(SurveyDO::getRespondentScope, survey.getRespondentScope(), JDBC_TYPE_INTEGER)
                .set(SurveyDO::getPerRespondentLimit, survey.getPerRespondentLimit(), JDBC_TYPE_INTEGER)
                .set(SurveyDO::getStartTime, survey.getStartTime(), JDBC_TYPE_TIMESTAMP)
                .set(SurveyDO::getEndTime, survey.getEndTime(), JDBC_TYPE_TIMESTAMP)
                .set(SurveyDO::getMaxAnswerCount, survey.getMaxAnswerCount())
                .eq(SurveyDO::getId, survey.getId()));
    }

}

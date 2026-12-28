package cn.iocoder.yudao.module.survey.dal.mysql.survey;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyPageReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyViewTypeEnum;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyMyRespBO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

// TODO @AI：感觉这个 mapper 有点复杂，代码风格不太 yudao 噢；
/**
 * 问卷主档 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface SurveyMapper extends BaseMapperX<SurveyDO> {

    // TODO @AI：看看怎么 mybatis plus 操作，更干净点；
    /**
     * 员工问卷列表的查询列；标题取当前发布版本，缺少发布版本的旧问卷取主档标题
     */
    String MY_COLUMNS = "s.id AS survey_id, COALESCE(v.title, s.title) AS title, s.anonymous, s.status, "
            + "s.start_time, s.end_time, s.per_target_limit, s.max_answer_count, s.answer_count, "
            + "COALESCE(t.submit_count, 0) AS submit_count, t.last_submit_time";
    // TODO @AI：看看怎么 mybatis plus 操作，更干净点；
    /**
     * 关联当前发布版本；外连接保留缺少发布版本的旧问卷
     */
    String PUBLISHED_VERSION_JOIN = "LEFT JOIN survey_version v ON v.survey_id = s.id AND v.version = s.version "
            + "AND v.deleted = 0 ";

    default PageResult<SurveyDO> selectPage(SurveyPageReqVO reqVO, Collection<Long> groupIds,
                                            Long userId, boolean admin) {
        LambdaQueryWrapperX<SurveyDO> wrapper = buildQueryWrapper(reqVO, groupIds, userId, admin);
        wrapper.eqIfPresent(SurveyDO::getStatus, reqVO.getStatus());
        wrapper.orderByDesc(SurveyDO::getId);
        return selectPage(reqVO, excludeLargeColumns(wrapper));
    }

    // TODO @AI：这个是不是不用写“构建列表的公共查询条件：标题、标签、创建时间、分组与用户可见范围；除回收站视图外，不包含回收站中的问卷”；
    /**
     * 按列表的筛选条件，统计指定状态的问卷数量
     */
    default Long selectCountByStatus(SurveyPageReqVO reqVO, Collection<Long> groupIds,
                                     Long userId, boolean admin, Integer status) {
        LambdaQueryWrapperX<SurveyDO> wrapper = buildQueryWrapper(reqVO, groupIds, userId, admin);
        wrapper.eq(SurveyDO::getStatus, status);
        return selectCount(wrapper);
    }

    /**
     * 构建列表的公共查询条件：标题、标签、创建时间、分组与用户可见范围；除回收站视图外，不包含回收站中的问卷
     */
    static LambdaQueryWrapperX<SurveyDO> buildQueryWrapper(SurveyPageReqVO reqVO, Collection<Long> groupIds,
                                                           Long userId, boolean admin) {
        LambdaQueryWrapperX<SurveyDO> wrapper = new LambdaQueryWrapperX<SurveyDO>()
                .likeIfPresent(SurveyDO::getTitle, reqVO.getTitle())
                .betweenIfPresent(SurveyDO::getCreateTime, reqVO.getCreateTime());
        // TODO @AI：这里有个 find inset 方法，不过当前分支没有，后续挪过来；
        if (StrUtil.isNotBlank(reqVO.getTag())) {
            wrapper.apply("(" + MyBatisUtils.findInSet("tags") + ")", reqVO.getTag());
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
            wrapper.ne(SurveyDO::getOwnerId, userId);
            wrapper.inSql(SurveyDO::getId, buildCollaboratedSql(userId));
        } else {
            appendVisible(wrapper, userId, admin);
        }
        return wrapper;
    }

    /**
     * 追加可见范围：管理员不限制，其余为负责人或协作者
     */
    static void appendVisible(LambdaQueryWrapper<SurveyDO> wrapper, Long userId, boolean admin) {
        if (admin) {
            return;
        }
        wrapper.and(w -> w.eq(SurveyDO::getOwnerId, userId)
                .or().inSql(SurveyDO::getId, buildCollaboratedSql(userId)));
    }

    /**
     * 构建用户参与协作的问卷编号子查询
     */
    // TODO @AI：能不能 mybatis plus join 噢；
    static String buildCollaboratedSql(Long userId) {
        return "SELECT survey_id FROM survey_permission WHERE deleted = 0 AND user_id = " + userId;
    }

    /**
     * 排除 content 与 4 个设置分区，返回其余字段
     */
    // TODO @AI：是不是简单点，字段都查噢？性能应该还好吧；
    static LambdaQueryWrapper<SurveyDO> excludeLargeColumns(LambdaQueryWrapper<SurveyDO> wrapper) {
        return wrapper.select(SurveyDO.class, field -> !StrUtil.equalsAny(field.getProperty(),
                "content", "collect", "channels", "webhooks", "publicQueries"));
    }

    /**
     * 按编号查询问卷，在回收站中时返回空
     */
    // TODO @AI：是不是简单点，字段都查噢？性能应该还好吧；然后，一些状态应该是 service 处理吧，不然 mapper 太乱了；
    default SurveyDO selectByIdAndNotRecycled(Long id) {
        return selectOne(new LambdaQueryWrapperX<SurveyDO>()
                .eq(SurveyDO::getId, id)
                .in(SurveyDO::getStatus, SurveyStatusEnum.ACTIVE_STATUSES));
    }

    /**
     * 按编号查询问卷列表，不包含回收站中的问卷；不返回 content 与 4 个设置分区，调用方不能读取它们
     */
    // TODO @AI：是不是简单点，字段都查噢？性能应该还好吧；
    default List<SurveyDO> selectSimpleListByIds(Collection<Long> ids) {
        return selectList(excludeLargeColumns(new LambdaQueryWrapperX<SurveyDO>()
                .in(SurveyDO::getId, ids)
                .in(SurveyDO::getStatus, SurveyStatusEnum.ACTIVE_STATUSES)));
    }

    /**
     * 查询问卷的草稿内容，用于与线上版本比较；包含回收站中的问卷，只返回参与比较的字段
     */
    // TODO @AI：是不是简单点，字段都查噢？性能应该还好吧；
    default List<SurveyDO> selectDraftListByIds(Collection<Long> ids) {
        return selectList(new LambdaQueryWrapperX<SurveyDO>()
                .select(SurveyDO::getId, SurveyDO::getTitle, SurveyDO::getDescription,
                        SurveyDO::getAnonymous, SurveyDO::getContent, SurveyDO::getVersion)
                .in(SurveyDO::getId, ids));
    }

    /**
     * 查询用户最近编辑的问卷：负责或协作
     */
    default List<SurveyDO> selectRecentList(Long userId, Integer status, int limit) {
        LambdaQueryWrapperX<SurveyDO> wrapper = new LambdaQueryWrapperX<SurveyDO>()
                .eqIfPresent(SurveyDO::getStatus, status);
        wrapper.in(SurveyDO::getStatus, SurveyStatusEnum.ACTIVE_STATUSES);
        appendVisible(wrapper, userId, false);
        wrapper.orderByDesc(SurveyDO::getUpdateTime).orderByDesc(SurveyDO::getId);
        return selectListLimitN(excludeLargeColumns(wrapper), limit);
    }

    /**
     * 统计首页的问卷数量：负责或协作
     */
    default Long selectCountByVisible(Long userId, boolean admin, Integer status) {
        LambdaQueryWrapperX<SurveyDO> wrapper = new LambdaQueryWrapperX<SurveyDO>()
                .eqIfPresent(SurveyDO::getStatus, status);
        wrapper.in(SurveyDO::getStatus, SurveyStatusEnum.ACTIVE_STATUSES);
        appendVisible(wrapper, userId, admin);
        return selectCount(wrapper);
    }

    /**
     * 按分组统计问卷数量，不含未分组与回收站中的问卷
     *
     * @return 数量 Map，Key 为分组编号
     */
    // TODO @AI：使用 mybatis plus join？ 可以优化这个么？
    default Map<Long, Integer> selectSurveyCountMapByGroupId() {
        // TODO @AI：“group_id AS groupId”好像不需要这个呀？因为我们有个 map 解决了这个问题，我记得；
        List<Map<String, Object>> rows = selectMaps(new QueryWrapper<SurveyDO>()
                .select("group_id AS groupId", "COUNT(*) AS surveyCount")
                .isNotNull("group_id")
                .in("status", SurveyStatusEnum.ACTIVE_STATUSES)
                .groupBy("group_id"));
        return convertMap(rows, row -> MapUtil.getLong(row, "groupId"), row -> MapUtil.getInt(row, "surveyCount"));
    }

    /**
     * 查询存在答卷的问卷编号，包含作废与已删除的答卷
     */
    // TODO @AI：这个可以这么优化么？减少 xml；
    @Select("<script>SELECT s.id FROM survey_survey s WHERE s.id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + " AND EXISTS (SELECT 1 FROM survey_answer r WHERE r.survey_id = s.id)</script>")
    List<Long> selectIdListHasAnswer(@Param("ids") Collection<Long> ids);

    /**
     * 统计用户负责或协作的问卷的回收总量
     *
     * @param statuses 参与统计的问卷状态
     */
    // TODO @AI：这个可以这么优化么？减少 xml；
    @Select("<script>SELECT COALESCE(SUM(s.answer_count), 0) FROM survey_survey s "
            + "WHERE s.deleted = 0 AND s.status IN "
            + "<foreach collection='statuses' item='status' open='(' separator=',' close=')'>#{status}</foreach> "
            + "AND (s.owner_id = #{userId} "
            + "OR s.id IN (SELECT p.survey_id FROM survey_permission p WHERE p.deleted = 0 AND p.user_id = #{userId}))</script>")
    Long selectAnswerCountSum(@Param("userId") Long userId, @Param("statuses") Collection<Integer> statuses);

    /**
     * 分页查询员工待填的内部问卷，临期优先
     *
     * @param status 收集中的问卷状态
     * @param accessMode 内部员工的访问模式
     * @param allScope 全体员工的投放范围
     * @param specifiedScope 指定员工的投放范围
     * @param source 指定员工时，要求的填报对象来源
     */
    // TODO @AI：这个可以这么优化么？减少 xml；
    @Select("SELECT " + MY_COLUMNS + " FROM survey_survey s "
            + "LEFT JOIN survey_target t ON t.survey_id = s.id AND t.user_id = #{userId} AND t.deleted = 0 "
            + PUBLISHED_VERSION_JOIN
            + "WHERE s.deleted = 0 AND s.status = #{status} AND s.access_mode = #{accessMode} "
            + "AND (s.target_scope = #{allScope} OR (s.target_scope = #{specifiedScope} AND t.source = #{source})) "
            + "AND (s.start_time IS NULL OR s.start_time <= #{now}) AND (s.end_time IS NULL OR s.end_time > #{now}) "
            + "AND (s.per_target_limit IS NULL OR COALESCE(t.submit_count, 0) < s.per_target_limit) "
            + "AND (s.max_answer_count IS NULL OR s.answer_count < s.max_answer_count) "
            + "ORDER BY CASE WHEN s.end_time IS NULL THEN 1 ELSE 0 END, s.end_time, s.id DESC")
    IPage<SurveyMyRespBO> selectTodoPage(IPage<SurveyMyRespBO> page, @Param("userId") Long userId,
                                         @Param("now") LocalDateTime now, @Param("status") Integer status,
                                         @Param("accessMode") Integer accessMode,
                                         @Param("allScope") Integer allScope,
                                         @Param("specifiedScope") Integer specifiedScope,
                                         @Param("source") Integer source);

    /**
     * 分页查询员工已填的内部问卷
     */
    // TODO @AI：这个可以这么优化么？减少 xml；
    @Select("<script>SELECT " + MY_COLUMNS + ", s.access_mode, s.target_scope, t.source FROM survey_survey s "
            + "INNER JOIN survey_target t ON t.survey_id = s.id AND t.user_id = #{userId} AND t.deleted = 0 "
            + PUBLISHED_VERSION_JOIN
            + "WHERE s.deleted = 0 AND s.status IN "
            + "<foreach collection='statuses' item='status' open='(' separator=',' close=')'>#{status}</foreach> "
            + "AND t.submit_count > 0 ORDER BY s.id DESC</script>")
    IPage<SurveyMyRespBO> selectDonePage(IPage<SurveyMyRespBO> page, @Param("userId") Long userId,
                                         @Param("statuses") Collection<Integer> statuses);

    default int updateByIdAndOwnerId(Long id, Long ownerId, SurveyDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<SurveyDO>()
                .eq(SurveyDO::getId, id)
                .eq(SurveyDO::getOwnerId, ownerId)
                .in(SurveyDO::getStatus, SurveyStatusEnum.ACTIVE_STATUSES));
    }

    /**
     * 移动问卷到指定分组，不改变更新时间；分组为空时移到未分组
     */
    default int updateGroupIdByIds(Collection<Long> ids, Long groupId) {
        return update(new LambdaUpdateWrapper<SurveyDO>()
                .set(SurveyDO::getGroupId, groupId, JDBC_TYPE_BIGINT)
                // TODO @AI：为什么需要有 update_time = update_time 噢？感觉 update time 可以变化吧？有什么特殊的地方么？
                .setSql("update_time = update_time")
                .in(SurveyDO::getId, ids));
    }

    /**
     * 将分组下的问卷移到未分组，包含回收站中的问卷
     */
    default int updateListGroupIdNullByGroupId(Long groupId) {
        return update(new LambdaUpdateWrapper<SurveyDO>()
                .set(SurveyDO::getGroupId, null, JDBC_TYPE_BIGINT)
                // TODO @AI：为什么需要有 update_time = update_time 噢？感觉 update time 可以变化吧？有什么特殊的地方么？
                .setSql("update_time = update_time")
                .eq(SurveyDO::getGroupId, groupId));
    }

    /**
     * 有效提交：总量加 1；问卷已停止收集、匿名口径变化或总量已满时影响 0 行
     */
    default int updateAnswerCountIncr(Long id, Boolean anonymous) {
        return update(buildCollectingWrapper(id, anonymous)
                .setIncrBy(SurveyDO::getAnswerCount, 1)
                // TODO @AI：max_answer_count 是不是应该有个 0 噢？不应该是 null 噢；
                .apply("(max_answer_count IS NULL OR answer_count < max_answer_count)"));
    }

    /**
     * 甄别淘汰：不增加总量，只校验问卷仍在收集且匿名口径一致
     */
    // TODO @AI：“updateForScreened”这个方法命名有点看不懂，不像 updateAnswerCountIncr 这么直观；
    default int updateForScreened(Long id, Boolean anonymous) {
        return update(buildCollectingWrapper(id, anonymous));
    }

    /**
     * 构建收集中且匿名口径一致的更新条件，不改变更新时间
     */
    static LambdaUpdateWrapper<SurveyDO> buildCollectingWrapper(Long id, Boolean anonymous) {
        return new LambdaUpdateWrapper<SurveyDO>()
                .setSql("update_time = update_time")
                .eq(SurveyDO::getId, id)
                .eq(SurveyDO::getStatus, SurveyStatusEnum.COLLECTING.getStatus())
                .eq(SurveyDO::getAnonymous, anonymous);
    }

    // TODO @AI：能不能通过 update 接口，不要写注释；
    /**
     * 恢复答卷：总量加 1，不要求正在收集
     */
    @Update("UPDATE survey_survey SET answer_count = answer_count + 1, update_time = update_time "
            + "WHERE id = #{id} AND deleted = 0 AND (max_answer_count IS NULL OR answer_count < max_answer_count)")
    int updateAnswerCountForRestore(@Param("id") Long id);

    // TODO @AI：能不能通过 update 接口，不要写注释；
    @Update("UPDATE survey_survey SET answer_count = answer_count - 1, update_time = update_time "
            + "WHERE id = #{id} AND deleted = 0 AND answer_count > 0")
    int updateAnswerCountDecr(@Param("id") Long id);

    /**
     * 浏览数加 1，不改变更新时间
     */
    // TODO @AI：能不能通过 update 接口，不要写注释；
    @Update("UPDATE survey_survey SET view_count = view_count + 1, update_time = update_time WHERE id = #{id}")
    int updateViewCountIncr(@Param("id") Long id);

    /**
     * 更新收集设置及其独立字段，均以传入的问卷为准，空值会被清空
     */
    default int updateCollectById(SurveyDO survey) {
        return update(new SurveyDO().setCollect(survey.getCollect()), new LambdaUpdateWrapper<SurveyDO>()
                .set(SurveyDO::getAccessMode, survey.getAccessMode())
                .set(SurveyDO::getTargetScope, survey.getTargetScope(), JDBC_TYPE_INTEGER)
                .set(SurveyDO::getPerTargetLimit, survey.getPerTargetLimit(), JDBC_TYPE_INTEGER)
                .set(SurveyDO::getStartTime, survey.getStartTime(), JDBC_TYPE_TIMESTAMP)
                .set(SurveyDO::getEndTime, survey.getEndTime(), JDBC_TYPE_TIMESTAMP)
                .set(SurveyDO::getMaxAnswerCount, survey.getMaxAnswerCount(), JDBC_TYPE_INTEGER)
                .eq(SurveyDO::getId, survey.getId()));
    }

}

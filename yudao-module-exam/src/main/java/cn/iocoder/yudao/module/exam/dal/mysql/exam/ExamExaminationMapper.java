package cn.iocoder.yudao.module.exam.dal.mysql.exam;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationPageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationDisplayStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 考试场次 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamExaminationMapper extends BaseMapperX<ExamExaminationDO> {

    default PageResult<ExamExaminationDO> selectPage(ExamExaminationPageReqVO reqVO, Collection<Long> categoryIds,
                                              LocalDateTime now) {
        LambdaQueryWrapperX<ExamExaminationDO> query = new LambdaQueryWrapperX<ExamExaminationDO>()
                .likeIfPresent(ExamExaminationDO::getName, reqVO.getName())
                .inIfPresent(ExamExaminationDO::getCategoryId, categoryIds)
                .eqIfPresent(ExamExaminationDO::getPaperId, reqVO.getPaperId())
                .betweenIfPresent(ExamExaminationDO::getStartTime, reqVO.getStartTime())
                .orderByDesc(ExamExaminationDO::getId);
        appendDisplayStatus(query, reqVO.getDisplayStatus(), now);
        return selectPage(reqVO, query);
    }

    /**
     * 拼接展示状态的条件；时间由应用传入，避免数据库时区不同
     */
    static void appendDisplayStatus(LambdaQueryWrapperX<ExamExaminationDO> query, Integer displayStatus, LocalDateTime now) {
        if (displayStatus == null) {
            return;
        }
        if (ExamExaminationDisplayStatusEnum.DRAFT.getStatus().equals(displayStatus)) {
            query.eq(ExamExaminationDO::getStatus, ExamExaminationStatusEnum.DRAFT.getStatus());
            return;
        }
        if (ExamExaminationDisplayStatusEnum.ARCHIVED.getStatus().equals(displayStatus)) {
            query.eq(ExamExaminationDO::getStatus, ExamExaminationStatusEnum.ARCHIVED.getStatus());
            return;
        }
        query.eq(ExamExaminationDO::getStatus, ExamExaminationStatusEnum.PUBLISHED.getStatus());
        if (ExamExaminationDisplayStatusEnum.NOT_STARTED.getStatus().equals(displayStatus)) {
            query.gt(ExamExaminationDO::getStartTime, now);
        } else if (ExamExaminationDisplayStatusEnum.ONGOING.getStatus().equals(displayStatus)) {
            query.le(ExamExaminationDO::getStartTime, now).gt(ExamExaminationDO::getEndTime, now);
        } else {
            query.le(ExamExaminationDO::getEndTime, now);
        }
    }

    default ExamExaminationDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ExamExaminationDO::getId, id);
    }

    default List<ExamExaminationDO> selectListByDisplayStatus(Integer displayStatus, LocalDateTime now) {
        LambdaQueryWrapperX<ExamExaminationDO> query = new LambdaQueryWrapperX<>();
        query.orderByAsc(ExamExaminationDO::getEndTime);
        appendDisplayStatus(query, displayStatus, now);
        return selectList(query);
    }

    /**
     * 按编号升序，分批查询已截止、且成绩未公布的考试
     *
     * @param lastId 上一批的最大编号；首批传 0
     */
    default List<ExamExaminationDO> selectListByScoreUnpublished(Integer status, Integer scoreVisibleType,
                                                                 LocalDateTime endTime, Long lastId, int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<ExamExaminationDO>()
                .eq(ExamExaminationDO::getStatus, status)
                .eq(ExamExaminationDO::getScoreVisibleType, scoreVisibleType)
                .isNull(ExamExaminationDO::getScorePublishTime)
                .le(ExamExaminationDO::getEndTime, endTime)
                .gt(ExamExaminationDO::getId, lastId)
                .orderByAsc(ExamExaminationDO::getId), limit);
    }

    default List<ExamExaminationDO> selectListByStatuses(Collection<Integer> statuses) {
        return selectList(new LambdaQueryWrapperX<ExamExaminationDO>()
                .in(ExamExaminationDO::getStatus, statuses)
                .orderByDesc(ExamExaminationDO::getId));
    }

    default List<ExamExaminationDO> selectListByStatusAndPaused(Integer status, Boolean paused) {
        return selectList(ExamExaminationDO::getStatus, status, ExamExaminationDO::getPaused, paused);
    }

    default List<ExamExaminationDO> selectListByMarkerUserId(Long userId) {
        return selectList(new LambdaQueryWrapperX<ExamExaminationDO>()
                .apply(MyBatisUtils.findInSet("marker_user_ids"), userId));
    }

    default int updateByIdAndStatus(Long id, Integer status, ExamExaminationDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<ExamExaminationDO>()
                .eq(ExamExaminationDO::getId, id)
                .eq(ExamExaminationDO::getStatus, status));
    }

    /**
     * 按状态更新考试的配置；允许清空证书模板、阅卷时间窗
     */
    default int updateExamByIdAndStatus(Long id, Integer status, ExamExaminationDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapperX<ExamExaminationDO>()
                .eq(ExamExaminationDO::getId, id)
                .eq(ExamExaminationDO::getStatus, status)
                .setNullIfAbsent(updateObj, ExamExaminationDO::getCertificateTemplateId,
                        ExamExaminationDO::getMarkStartTime, ExamExaminationDO::getMarkEndTime));
    }

    /**
     * 恢复考试：取消暂停，并清空暂停时间
     */
    default int updatePausedToFalseById(Long id) {
        ExamExaminationDO updateObj = new ExamExaminationDO().setPaused(false);
        return update(updateObj, new LambdaUpdateWrapper<ExamExaminationDO>()
                .eq(ExamExaminationDO::getId, id)
                .set(ExamExaminationDO::getPauseTime, null));
    }

    default int updateScorePublishTimeIfNull(Long id, LocalDateTime scorePublishTime) {
        ExamExaminationDO updateObj = new ExamExaminationDO().setScorePublishTime(scorePublishTime);
        return update(updateObj, new LambdaUpdateWrapper<ExamExaminationDO>()
                .eq(ExamExaminationDO::getId, id)
                .eq(ExamExaminationDO::getStatus, ExamExaminationStatusEnum.PUBLISHED.getStatus())
                .isNull(ExamExaminationDO::getScorePublishTime));
    }

    default Long selectCountByCertificateTemplateId(Long certificateTemplateId) {
        return selectCount(ExamExaminationDO::getCertificateTemplateId, certificateTemplateId);
    }

    default Long selectCountByPaperId(Long paperId) {
        return selectCount(ExamExaminationDO::getPaperId, paperId);
    }

    default Map<Long, Long> selectCountMapGroupByCategoryId(Collection<Long> categoryIds) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ExamExaminationDO>()
                .select("category_id, COUNT(id) AS total_count")
                .in("category_id", categoryIds)
                .groupBy("category_id"));
        return convertMap(result, row -> MapUtil.getLong(row, "category_id"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

    default Map<Long, Long> selectCountMapGroupByPaperId(Collection<Long> paperIds) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ExamExaminationDO>()
                .select("paper_id, COUNT(id) AS total_count")
                .in("paper_id", paperIds)
                .groupBy("paper_id"));
        return convertMap(result, row -> MapUtil.getLong(row, "paper_id"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

}

package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota.*;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyOptionQuotaMapper;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionQuotaTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuotaFullStrategyEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryService;
import cn.iocoder.yudao.module.survey.util.SurveySlotUtils;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static cn.hutool.core.date.DatePattern.PURE_DATE_FORMATTER;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;

/**
 * 问卷名额 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class SurveyOptionQuotaServiceImpl implements SurveyOptionQuotaService {

    @Resource
    private SurveyOptionQuotaMapper optionQuotaMapper;

    @Resource
    private SurveyPermissionService permissionService;
    @Resource
    private SurveyVersionService versionService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private SurveyService surveyService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private SurveyAnswerQueryService answerQueryService;

    // ========== 管理 ==========

    @Override
    public List<SurveyOptionQuotaRespVO> getQuotaList(Long surveyId, String questionKey, Long userId) {
        // 1. 校验权限
        SurveyDO survey = permissionService.validateSurveyReadable(surveyId, userId);

        // 2. 查询名额，题目为空时查询全部；交叉配额关联两道题，因此查询后再过滤
        List<SurveyOptionQuotaDO> quotas = filterList(optionQuotaMapper.selectListBySurveyId(surveyId, null),
                quota -> StrUtil.isEmpty(questionKey) || quota.getQuestionKey().equals(questionKey)
                        || SurveySlotKeyUtils.getQuestionKeys(quota.getQuestionKey()).contains(questionKey));
        if (CollUtil.isEmpty(quotas)) {
            return Collections.emptyList();
        }

        // 3. 标记题目或选项已被删除的名额
        Map<String, SurveyQuestion> questionMap = getQuestionMap(survey);
        return convertList(quotas, quota -> BeanUtils.toBean(quota, SurveyOptionQuotaRespVO.class)
                .setRemoved(!SurveySlotUtils.exists(questionMap, buildSlot(quota))));
    }

    private static SurveySlot buildSlot(SurveyOptionQuotaDO quota) {
        return new SurveySlot(quota.getQuestionKey(), quota.getType(), quota.getItemKey());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createQuotaList(SurveyOptionQuotaCreateListReqVO createReqVO, Long userId) {
        // 1.1 锁定问卷，避免统计已占用数之后、新增名额之前，又有答卷提交而漏计
        Long surveyId = createReqVO.getSurveyId();
        surveyService.lockSurvey(surveyId);
        // 1.2 校验
        SurveyDO survey = permissionService.validateSurveyWritable(surveyId, userId);
        Map<String, SurveyQuestion> questionMap = getQuestionMap(survey);
        Map<SurveySlot, SurveyOptionQuotaDO> quotaMap = new TreeMap<>(SurveySlotKeyUtils.COMPARATOR);
        for (SurveyOptionQuotaCreateListReqVO.Item item : createReqVO.getItems()) {
            SurveySlot slot = validateSlot(questionMap, item);
            if (quotaMap.put(slot, new SurveyOptionQuotaDO().setSurveyId(surveyId)
                    .setQuestionKey(slot.getQuestionKey()).setType(slot.getType()).setItemKey(slot.getItemKey())
                    .setLimitCount(item.getLimitCount()).setFullStrategy(item.getFullStrategy())) != null) {
                throw exception(QUOTA_EXISTS);
            }
        }
        // 1.3 校验没有重复；题目调整过顺序时，已有的交叉配额可能是相反的写法
        Set<SurveySlot> checkSlots = new HashSet<>(quotaMap.keySet());
        checkSlots.addAll(convertSet(quotaMap.keySet(), SurveyOptionQuotaServiceImpl::reverseCrossSlot,
                SurveyOptionQuotaServiceImpl::isCross));
        if (CollUtil.isNotEmpty(getExistSlots(surveyId, checkSlots))) {
            throw exception(QUOTA_EXISTS);
        }

        // 2. 新增；已有答卷时，把已占用数初始化为实际值，否则会超发
        Map<SurveySlot, Integer> usedCountMap = getUsedCountMap(surveyId,
                convertSet(quotaMap.keySet(), SurveySlot::getQuestionKey, SurveyOptionQuotaServiceImpl::isCross));
        quotaMap.forEach((slot, quota) -> quota.setUsedCount(usedCountMap.getOrDefault(slot, 0)));
        optionQuotaMapper.insertBatch(quotaMap.values());
    }

    /**
     * 获得已设置名额的槽位
     */
    private Set<SurveySlot> getExistSlots(Long surveyId, Collection<SurveySlot> slots) {
        Set<SurveySlot> existSlots = convertSet(optionQuotaMapper.selectListBySurveyIdAndQuestionKeysAndItemKeys(surveyId,
                convertSet(slots, SurveySlot::getQuestionKey), convertSet(slots, SurveySlot::getItemKey)),
                SurveyOptionQuotaServiceImpl::buildSlot);
        existSlots.retainAll(slots);
        return existSlots;
    }

    private static boolean isCross(SurveySlot slot) {
        return SurveyOptionQuotaTypeEnum.CROSS.getType().equals(slot.getType());
    }

    /**
     * 交换交叉配额的两道题，得到含义相同的槽位
     */
    private static SurveySlot reverseCrossSlot(SurveySlot slot) {
        String[] questionKeys = SurveySlotKeyUtils.splitCrossKey(slot.getQuestionKey());
        String[] optionKeys = SurveySlotKeyUtils.splitCrossKey(slot.getItemKey());
        return SurveySlotKeyUtils.cross(questionKeys[1], questionKeys[0], optionKeys[1], optionKeys[0]);
    }

    /**
     * 校验交叉配额的两道题与选项，并按题目顺序构建槽位，避免同一组合出现两种写法
     */
    @VisibleForTesting
    static SurveySlot validateCrossSlot(Map<String, SurveyQuestion> questionMap,
                                        SurveyOptionQuotaCreateListReqVO.Item item) {
        // 1. 校验题目与选项
        SurveySlot slot = new SurveySlot(item.getQuestionKey(), SurveyOptionQuotaTypeEnum.CROSS.getType(), item.getItemKey());
        if (!SurveySlotUtils.exists(questionMap, slot)) {
            throw exception(QUOTA_CROSS_QUESTION_INVALID);
        }
        if (slot.getQuestionKey().length() > SurveyOptionQuotaDO.QUESTION_KEY_MAX_LENGTH) {
            throw exception(QUOTA_CROSS_KEY_TOO_LONG, SurveyOptionQuotaDO.QUESTION_KEY_MAX_LENGTH - 1);
        }
        // 2. 按题目顺序排列
        String[] questionKeys = SurveySlotKeyUtils.splitCrossKey(slot.getQuestionKey());
        List<String> orderKeys = new ArrayList<>(questionMap.keySet());
        return orderKeys.indexOf(questionKeys[0]) > orderKeys.indexOf(questionKeys[1]) ? reverseCrossSlot(slot) : slot;
    }

    /**
     * 校验名额对应的选项、矩阵格或交叉组合存在，并构建槽位；预约时段只能批量生成
     */
    @VisibleForTesting
    static SurveySlot validateSlot(Map<String, SurveyQuestion> questionMap,
                                   SurveyOptionQuotaCreateListReqVO.Item item) {
        if (SurveySlotKeyUtils.getQuestionKeys(item.getQuestionKey()).size() > 1) {
            return validateCrossSlot(questionMap, item);
        }
        // 1. 校验题目存在，且支持单独设置名额
        SurveyQuestion question = questionMap.get(item.getQuestionKey());
        if (question == null || SurveyQuestionTypeEnum.BOOKING.getType().equals(question.getType())
                || !SurveySlotKeyUtils.isQuotable(question.getType())) {
            throw exception(QUOTA_QUESTION_INVALID);
        }
        // 2. 构建槽位：固定矩阵按单元格，其它按选项
        SurveyOptionQuotaTypeEnum type = SurveyQuestionTypeEnum.of(question.getType()).isFixedMatrix()
                ? SurveyOptionQuotaTypeEnum.MATRIX : SurveyOptionQuotaTypeEnum.OPTION;
        SurveySlot slot = new SurveySlot(question.getKey(), type.getType(), item.getItemKey());
        // 3. 校验选项或单元格存在
        if (!SurveySlotUtils.exists(questionMap, slot)) {
            throw exception(QUOTA_QUESTION_INVALID);
        }
        return slot;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyOptionQuotaCreateBookingListRespVO createBookingQuotaList(
            SurveyOptionQuotaCreateBookingListReqVO createReqVO, Long userId) {
        // 1.1 锁定问卷后再校验权限，避免同时生成时产生重复的时段
        Long surveyId = createReqVO.getSurveyId();
        String questionKey = createReqVO.getQuestionKey();
        boolean updateExisting = Boolean.TRUE.equals(createReqVO.getUpdateExisting());
        surveyService.lockSurvey(surveyId);
        SurveyDO survey = permissionService.validateSurveyWritable(surveyId, userId);
        // 1.2 校验题目
        SurveyQuestion question = getQuestionMap(survey).get(questionKey);
        if (question == null || !SurveyQuestionTypeEnum.BOOKING.getType().equals(question.getType())) {
            throw exception(QUOTA_QUESTION_INVALID);
        }

        // 2.1 按规则生成时段；已开始的没有意义，不生成，计入跳过数量
        TreeMap<SurveySlot, LocalDateTime> slotMap = buildBookingSlotMap(createReqVO);
        int totalCount = slotMap.size();
        LocalDateTime now = LocalDateTime.now();
        slotMap.values().removeIf(startTime -> startTime.isBefore(now));
        Set<SurveySlot> slots = slotMap.keySet();
        // 2.2 查询已存在的时段
        Map<SurveySlot, SurveyOptionQuotaDO> existQuotaMap = convertMap(
                optionQuotaMapper.selectListBySurveyId(surveyId, questionKey), SurveyOptionQuotaServiceImpl::buildSlot);

        // 3. 按槽位的统一顺序处理，与提交答卷更新名额的顺序一致
        SurveyOptionQuotaCreateBookingListRespVO respVO = new SurveyOptionQuotaCreateBookingListRespVO()
                .setSkipped(totalCount - slots.size());
        List<SurveyOptionQuotaDO> createQuotas = new ArrayList<>();
        for (SurveySlot slot : slots) {
            SurveyOptionQuotaDO existQuota = existQuotaMap.get(slot);
            if (existQuota == null) {
                createQuotas.add(new SurveyOptionQuotaDO().setSurveyId(surveyId).setQuestionKey(questionKey)
                        .setType(slot.getType()).setItemKey(slot.getItemKey()).setLimitCount(createReqVO.getLimitCount()).setUsedCount(0)
                        .setFullStrategy(SurveyQuotaFullStrategyEnum.DISABLE_OPTION.getStrategy()));
            } else if (updateExisting
                    && optionQuotaMapper.updateLimitCountById(
                    existQuota.getId(), createReqVO.getLimitCount(), null) > 0) {
                respVO.setUpdated(respVO.getUpdated() + 1);
            } else {
                respVO.setSkipped(respVO.getSkipped() + 1);
            }
        }
        if (CollUtil.isNotEmpty(createQuotas)) {
            optionQuotaMapper.insertBatch(createQuotas);
        }
        return respVO.setCreated(createQuotas.size());
    }

    /**
     * 按规则生成预约时段，包含已开始的时段
     *
     * @return 槽位与开始时间的映射，按槽位的统一顺序
     */
    private static TreeMap<SurveySlot, LocalDateTime> buildBookingSlotMap(SurveyOptionQuotaCreateBookingListReqVO reqVO) {
        TreeMap<SurveySlot, LocalDateTime> slotMap = new TreeMap<>(SurveySlotKeyUtils.COMPARATOR);
        int beginMinute = reqVO.getStartTime().getHour() * 60 + reqVO.getStartTime().getMinute();
        int endMinute = reqVO.getEndTime().getHour() * 60 + reqVO.getEndTime().getMinute();
        int step = reqVO.getIntervalMinutes() + ObjUtil.defaultIfNull(reqVO.getBreakMinutes(), 0);
        for (LocalDate date = reqVO.getStartDate(); !date.isAfter(reqVO.getEndDate()); date = date.plusDays(1)) {
            if (!reqVO.getWeekdays().contains(date.getDayOfWeek().getValue())) {
                continue;
            }
            for (int minute = beginMinute; minute + reqVO.getIntervalMinutes() <= endMinute; minute += step) {
                slotMap.put(SurveySlotKeyUtils.booking(reqVO.getQuestionKey(), PURE_DATE_FORMATTER.format(date),
                        formatMinute(minute) + "-" + formatMinute(minute + reqVO.getIntervalMinutes())),
                        date.atStartOfDay().plusMinutes(minute));
            }
        }
        return slotMap;
    }

    /**
     * 将分钟数格式化为 HHmm
     */
    private static String formatMinute(int minute) {
        return String.format("%02d%02d", minute / 60, minute % 60);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyOptionQuotaUpdateListRespVO updateQuotaList(SurveyOptionQuotaUpdateListReqVO updateReqVO, Long userId) {
        // 1. 校验
        permissionService.validateSurveyWritable(updateReqVO.getSurveyId(), userId);
        List<SurveyOptionQuotaDO> quotas = optionQuotaMapper.selectListBySurveyIdAndIds(
                updateReqVO.getSurveyId(), updateReqVO.getIds());
        if (CollUtil.isEmpty(quotas)) {
            throw exception(QUOTA_NOT_EXISTS);
        }

        // 2. 逐个更新；上限小于已占用数的不更新，返回给用户
        SurveyOptionQuotaUpdateListRespVO respVO = new SurveyOptionQuotaUpdateListRespVO();
        for (SurveyOptionQuotaDO quota : quotas) {
            if (optionQuotaMapper.updateLimitCountById(quota.getId(), updateReqVO.getLimitCount(),
                    updateReqVO.getFullStrategy()) > 0) {
                respVO.setUpdated(respVO.getUpdated() + 1);
            } else {
                respVO.getConflicts().add(new SurveyOptionQuotaUpdateListRespVO.Conflict(quota.getQuestionKey(),
                        quota.getType(), quota.getItemKey(), quota.getUsedCount()));
            }
        }
        return respVO;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteQuotaList(Long surveyId, Collection<Long> ids, Long userId) {
        permissionService.validateSurveyWritable(surveyId, userId);
        for (SurveyOptionQuotaDO quota : optionQuotaMapper.selectListBySurveyIdAndIds(surveyId, ids)) {
            if (optionQuotaMapper.deleteByIdAndSurveyIdAndUsedCount(quota.getId(), surveyId, 0) == 0) {
                throw exception(QUOTA_USED_CANNOT_DELETE);
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<SurveyOptionQuotaReconcileRespVO> reconcileQuotaList(Long surveyId, Long userId) {
        // 1. 锁定问卷，避免统计期间答卷被修改、作废；再校验权限与非收集中
        surveyService.lockSurvey(surveyId);
        SurveyDO survey = permissionService.validateSurveyWritable(surveyId, userId);
        if (SurveyStatusEnum.COLLECTING.getStatus().equals(survey.getStatus())) {
            throw exception(QUOTA_RECONCILE_NOT_PAUSED);
        }

        // 2. 按有效答卷重新统计，只更新有变化的名额
        List<SurveyOptionQuotaDO> quotas = optionQuotaMapper.selectListBySurveyId(surveyId, null);
        Map<SurveySlot, Integer> usedCountMap = getUsedCountMap(surveyId, convertSet(quotas,
                SurveyOptionQuotaDO::getQuestionKey, quota -> isCross(buildSlot(quota))));
        List<SurveyOptionQuotaReconcileRespVO> result = new ArrayList<>();
        for (SurveyOptionQuotaDO quota : quotas) {
            Integer usedCount = usedCountMap.getOrDefault(buildSlot(quota), 0);
            if (usedCount.equals(quota.getUsedCount())) {
                continue;
            }
            optionQuotaMapper.updateUsedCountById(quota.getId(), usedCount);
            result.add(new SurveyOptionQuotaReconcileRespVO(quota.getQuestionKey(), quota.getType(), quota.getItemKey(),
                    quota.getUsedCount(), usedCount, quota.getLimitCount()));
        }
        return result;
    }

    /**
     * 按有效答卷统计各槽位的占用数量
     *
     * @param surveyId 问卷编号
     * @param crossQuestionKeys 需要统计的交叉配额题对
     */
    private Map<SurveySlot, Integer> getUsedCountMap(Long surveyId, Collection<String> crossQuestionKeys) {
        Map<SurveySlot, Integer> usedCountMap = new HashMap<>();
        answerQueryService.forEachValidAnswer(surveyId, (answer, schema) ->
                appendCrossSlots(SurveySlotKeyUtils.build(schema, answer.getAnswers()), crossQuestionKeys)
                        .forEach(slot -> usedCountMap.merge(slot, 1, Integer::sum)));
        return usedCountMap;
    }

    /**
     * 在答案占用的槽位之后，追加占用的交叉配额槽位
     */
    private static List<SurveySlot> appendCrossSlots(Collection<SurveySlot> slots, Collection<String> crossQuestionKeys) {
        List<SurveySlot> result = new ArrayList<>(slots);
        result.addAll(SurveySlotKeyUtils.buildCross(slots, crossQuestionKeys));
        return result;
    }

    /**
     * 获得草稿与已发布版本的题目，同一题以草稿为准
     */
    private Map<String, SurveyQuestion> getQuestionMap(SurveyDO survey) {
        return SurveySlotUtils.getQuestionMap(survey, versionService.getVersion(survey.getId(), survey.getVersion()));
    }

    @Override
    public List<SurveyOptionQuotaDO> getQuotaListBySurveyId(Long surveyId) {
        return optionQuotaMapper.selectListBySurveyId(surveyId, null);
    }

    @Override
    public void copyQuotaList(Long sourceSurveyId, Long targetSurveyId) {
        // 1. 查询原问卷的名额
        List<SurveyOptionQuotaDO> sourceQuotas = optionQuotaMapper.selectListBySurveyId(sourceSurveyId, null);
        if (CollUtil.isEmpty(sourceQuotas)) {
            return;
        }

        // 2. 插入新问卷的名额
        List<SurveyOptionQuotaDO> quotas = BeanUtils.toBean(sourceQuotas, SurveyOptionQuotaDO.class, quota -> {
            quota.setId(null).setSurveyId(targetSurveyId).setUsedCount(0);
            quota.clean();
        });
        optionQuotaMapper.insertBatch(quotas);
    }

    @Override
    public void deleteQuotaListBySurveyId(Long surveyId) {
        optionQuotaMapper.deleteListBySurveyId(surveyId);
    }

    // ========== 填报 ==========

    @Override
    public List<SurveyQuotaRespVO> getPublicQuotaList(Long surveyId, SurveySchema schema) {
        // 1. 没有支持名额的题目时，无需查询
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(schema);
        if (!anyMatch(questionMap.values(), question -> SurveySlotKeyUtils.isQuotable(question.getType()))) {
            return Collections.emptyList();
        }

        // 2. 逐个构建名额余量
        LocalDateTime now = LocalDateTime.now();
        List<SurveyQuotaRespVO> result = new ArrayList<>();
        for (SurveyOptionQuotaDO quota : optionQuotaMapper.selectListBySurveyId(surveyId, null)) {
            // 2.1 跳过已删除的题目或选项
            SurveySlot slot = buildSlot(quota);
            if (!SurveySlotUtils.exists(questionMap, slot)) {
                continue;
            }
            SurveyQuestion question = questionMap.get(slot.getQuestionKey());
            boolean booking = SurveyOptionQuotaTypeEnum.BOOKING.getType().equals(slot.getType());
            // 2.2 判断是否展示余量：预约默认展示，选项与矩阵默认不展示；交叉配额须两道题都开启
            boolean showRemain = booking ? !Boolean.FALSE.equals(SurveyValueUtils.getProp(question, "showRemain"))
                    : SurveySlotKeyUtils.getQuestionKeys(slot.getQuestionKey()).stream()
                    .allMatch(key -> SurveyValueUtils.isTrueProp(questionMap.get(key), "showRemain"));
            // 2.3 不展示余量时，只返回是否已满
            int remain = Math.max(quota.getLimitCount() - quota.getUsedCount(), 0);
            result.add(new SurveyQuotaRespVO().setQuestionKey(quota.getQuestionKey())
                    .setType(quota.getType()).setItemKey(quota.getItemKey())
                    .setFullStrategy(quota.getFullStrategy()).setRemain(showRemain ? remain : null).setFull(remain == 0)
                    .setExpired(booking && SurveySlotUtils.isBookingExpired(question, slot, now)));
        }
        return result;
    }

    @Override
    public List<SurveyQuotaRespVO> getPreviewQuotaList(Long surveyId, SurveySchema schema) {
        // 1. 查询名额，跳过草稿中已删除的题目或选项
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(schema);
        List<SurveyOptionQuotaDO> quotas = filterList(optionQuotaMapper.selectListBySurveyId(surveyId, null),
                quota -> SurveySlotUtils.exists(questionMap, buildSlot(quota)));

        // 2. 按上限构建名额余量
        return convertList(quotas, quota -> new SurveyQuotaRespVO().setQuestionKey(quota.getQuestionKey())
                .setType(quota.getType()).setItemKey(quota.getItemKey()).setFullStrategy(quota.getFullStrategy())
                .setRemain(quota.getLimitCount()).setFull(quota.getLimitCount() <= 0).setExpired(false));
    }

    @Override
    public boolean isCollectStopped(Long surveyId, SurveySchema schema) {
        List<SurveyOptionQuotaDO> quotas = optionQuotaMapper.selectListBySurveyIdAndFull(surveyId,
                SurveyQuotaFullStrategyEnum.STOP_COLLECT.getStrategy());
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(schema);
        return anyMatch(quotas, quota -> SurveySlotUtils.exists(questionMap, buildSlot(quota)));
    }

    @Override
    public void validateBookingNotExpired(SurveySchema schema, Map<String, Object> answers,
                                          Collection<SurveySlot> slots) {
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(schema);
        LocalDateTime now = LocalDateTime.now();
        for (SurveySlot slot : slots) {
            if (SurveyOptionQuotaTypeEnum.BOOKING.getType().equals(slot.getType())
                    && SurveySlotUtils.isBookingExpired(questionMap.get(slot.getQuestionKey()), slot, now)) {
                throw exception(BOOKING_SLOT_EXPIRED,
                        SurveySlotUtils.getQuestionNumber(schema, answers, slot.getQuestionKey()));
            }
        }
    }

    @Override
    public void updateQuotaUsedCount(Long surveyId, SurveySchema schema, Map<String, Object> answers,
                                     Collection<SurveySlot> releaseSlots, Collection<SurveySlot> occupySlots) {
        // 1.1 补充交叉配额的槽位；在这里统一处理，提交、修改、作废、恢复、补录与导入都会生效
        Set<String> crossQuestionKeys = releaseSlots.isEmpty() && occupySlots.isEmpty() ? Collections.emptySet()
                : convertSet(optionQuotaMapper.selectListBySurveyIdAndType(surveyId,
                SurveyOptionQuotaTypeEnum.CROSS.getType()), SurveyOptionQuotaDO::getQuestionKey);
        // 1.2 只处理差集；释放与占用合并后统一排序，保证所有写路径更新名额的顺序一致，避免死锁
        TreeMap<SurveySlot, Boolean> changes = new TreeMap<>(SurveySlotKeyUtils.COMPARATOR);
        appendCrossSlots(releaseSlots, crossQuestionKeys).forEach(slot -> changes.put(slot, false));
        appendCrossSlots(occupySlots, crossQuestionKeys).forEach(slot -> {
            if (changes.remove(slot) == null) {
                changes.put(slot, true);
            }
        });
        if (changes.isEmpty()) {
            return;
        }

        // 2. 逐个槽位条件更新
        Set<SurveySlot> existSlots = getExistSlots(surveyId, changes.keySet());
        for (Map.Entry<SurveySlot, Boolean> change : changes.entrySet()) {
            SurveySlot slot = change.getKey();
            if (!existSlots.contains(slot)) {
                // 选项与矩阵未设置名额表示不限；预约时段必须由管理员生成
                if (change.getValue() && SurveyOptionQuotaTypeEnum.BOOKING.getType().equals(slot.getType())) {
                    throw buildQuotaFullException(schema, answers, slot);
                }
                continue;
            }
            if (!change.getValue()) {
                optionQuotaMapper.updateUsedCountDecr(surveyId, slot.getQuestionKey(), slot.getItemKey());
            } else if (optionQuotaMapper.updateUsedCountIncr(surveyId, slot.getQuestionKey(), slot.getItemKey()) == 0) {
                throw buildQuotaFullException(schema, answers, slot);
            }
        }
    }

    /**
     * 构建名额已满的异常，提示题号与选项名称
     */
    private static RuntimeException buildQuotaFullException(SurveySchema schema, Map<String, Object> answers,
                                                            SurveySlot slot) {
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(schema);
        if (isCross(slot)) {
            List<Object> params = new ArrayList<>();
            String[] questionKeys = SurveySlotKeyUtils.splitCrossKey(slot.getQuestionKey());
            String[] optionKeys = SurveySlotKeyUtils.splitCrossKey(slot.getItemKey());
            for (int i = 0; i < questionKeys.length; i++) {
                params.add(SurveySlotUtils.getQuestionNumber(schema, answers, questionKeys[i]));
                params.add(SurveySlotUtils.getLabel(questionMap.get(questionKeys[i]),
                        SurveySlotKeyUtils.option(questionKeys[i], optionKeys[i])));
            }
            return exception(QUOTA_CROSS_FULL, params.toArray());
        }
        SurveyQuestion question = questionMap.get(slot.getQuestionKey());
        return exception(QUOTA_FULL, SurveySlotUtils.getQuestionNumber(schema, answers, slot.getQuestionKey()),
                SurveySlotUtils.getLabel(question, slot));
    }

}

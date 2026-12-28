package cn.iocoder.yudao.module.exam.service.paper;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.*;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperRuleDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.paper.ExamPaperMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.paper.ExamPaperQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.paper.ExamPaperRuleMapper;
import cn.iocoder.yudao.module.exam.enums.category.ExamCategoryTypeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperStatusEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionDifficultyEnum;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import cn.iocoder.yudao.module.exam.util.ExamHtmlUtils;
import cn.iocoder.yudao.module.exam.util.ExamPaperUtils;
import cn.iocoder.yudao.module.exam.util.ExamQuestionUtils;
import com.google.common.annotations.VisibleForTesting;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.exam.dal.mysql.paper.ExamPaperQuestionMapper.RULE_ID_FIXED;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;

/**
 * 考试试卷 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ExamPaperServiceImpl implements ExamPaperService {

    /**
     * 单份试卷的最大题数
     */
    // TODO @AI：这个是不是没必要限制噢？
    private static final int MAX_QUESTION_COUNT = 300;
    /**
     * 单份试卷的最大总分（匹配 decimal(8,2)）
     */
    // TODO @AI：这个是不是没必要限制噢？
    private static final BigDecimal MAX_TOTAL_SCORE = new BigDecimal("999999.99");
    /**
     * 试卷名称的最大长度
     */
    private static final int NAME_MAX_LENGTH = 128;
    /**
     * 复制试卷时，名称追加的后缀
     */
    private static final String COPY_NAME_SUFFIX = " - 副本";
    /**
     * 批量插入时，每批的数量；快照较大，因此小于默认值
     */
    private static final int INSERT_BATCH_SIZE = 200;

    /**
     * 已发布试卷的冻结抽题缓存（试卷发布后规则与快照不可变，按租户与试卷编号隔离）
     */
    // TODO @AI：这个缓存是不是没意义噢？
    private final Cache<String, FrozenPaperCache> frozenPaperCache = CacheBuilder.newBuilder()
            .maximumSize(200)
            .expireAfterWrite(5, TimeUnit.MINUTES)
            .build();

    // TODO @AI：是不是每个 mapper 一个 service 噢？这样避免一个太大？controller 需要拆分么？
    @Resource
    private ExamPaperMapper paperMapper;
    @Resource
    private ExamPaperRuleMapper paperRuleMapper;
    @Resource
    private ExamPaperQuestionMapper paperQuestionMapper;

    @Resource
    private ExamCategoryService categoryService;
    @Resource
    private ExamBankService bankService;
    @Resource
    private ExamQuestionService questionService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamExaminationService examService;

    // ========== 基本信息 ==========

    @Override
    public Long createPaper(ExamPaperSaveReqVO createReqVO) {
        // 1. 校验分类
        categoryService.validateCategory(createReqVO.getCategoryId(), ExamCategoryTypeEnum.PAPER.getType());

        // 2. 插入
        ExamPaperDO paper = BeanUtils.toBean(createReqVO, ExamPaperDO.class);
        // TODO @AI：0L；
        paper.setCategoryId(ObjUtil.defaultIfNull(createReqVO.getCategoryId(), 0L))
                .setMode(ExamPaperModeEnum.FIXED.getMode()).setStatus(ExamPaperStatusEnum.DRAFT.getStatus())
                .setTotalScore(BigDecimal.ZERO).setObjectiveScore(BigDecimal.ZERO).setQuestionCount(0)
                .setSections(new ArrayList<>()).setVersion(0);
        paperMapper.insert(paper);
        return paper.getId();
    }

    @Override
    public void updatePaper(ExamPaperSaveReqVO updateReqVO) {
        // 1.1 校验存在，且为草稿
        ExamPaperDO paper = validatePaperDraft(updateReqVO.getId());
        // 1.2 校验分类；分类未变化时也校验，避免继续挂在已停用的分类下
        categoryService.validateCategory(updateReqVO.getCategoryId(), ExamCategoryTypeEnum.PAPER.getType());

        // 2. 更新
        ExamPaperDO updateObj = BeanUtils.toBean(updateReqVO, ExamPaperDO.class);
        updateObj.setCategoryId(ObjUtil.defaultIfNull(updateReqVO.getCategoryId(), 0L));
        if (paperMapper.updateByIdAndStatus(paper.getId(), ExamPaperStatusEnum.DRAFT.getStatus(), updateObj) == 0) {
            throw exception(PAPER_NOT_DRAFT);
        }
    }

    @Override
    public void updatePaperStatus(Long id, Integer status) {
        // 1. 校验状态：只支持已发布与已停用之间的切换
        validatePaperExists(id);
        // TODO @AI：这个是不是过度了？
        Integer published = ExamPaperStatusEnum.PUBLISHED.getStatus();
        Integer disabled = ExamPaperStatusEnum.DISABLED.getStatus();
        if (ObjUtil.notEqual(status, published) && ObjUtil.notEqual(status, disabled)) {
            throw exception(PAPER_STATUS_ERROR);
        }

        // 2. 更新
        // TODO @AI：这个是不是过度了？
        Integer oldStatus = ObjUtil.equal(status, published) ? disabled : published;
        if (paperMapper.updateByIdAndStatus(id, oldStatus, new ExamPaperDO().setStatus(status)) == 0) {
            throw exception(PAPER_STATUS_ERROR);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePaper(Long id) {
        // 1.1 校验存在
        validatePaperExists(id);
        // 1.2 校验没有被考试使用
        // TODO @AI：getExamCountMapByPaperIds 是不是有个单个读取的方法；
        Long examCount = examService.getExamCountMapByPaperIds(Collections.singleton(id)).get(id);
        if (examCount != null && examCount > 0) {
            throw exception(PAPER_USED_BY_EXAM, examCount);
        }

        // 2. 删除
        paperMapper.deleteById(id);
        paperRuleMapper.deleteListByPaperId(id);
        paperQuestionMapper.deleteListByPaperId(id);
        frozenPaperCache.invalidate(buildFrozenCacheKey(id));
    }

    /**
     * 校验试卷存在
     *
     * @param id 试卷编号
     * @return 试卷
     */
    @VisibleForTesting
    ExamPaperDO validatePaperExists(Long id) {
        ExamPaperDO paper = paperMapper.selectById(id);
        if (paper == null) {
            throw exception(PAPER_NOT_EXISTS);
        }
        return paper;
    }

    /**
     * 校验试卷存在，且为草稿
     *
     * @param id 试卷编号
     * @return 试卷
     */
    @VisibleForTesting
    ExamPaperDO validatePaperDraft(Long id) {
        ExamPaperDO paper = validatePaperExists(id);
        if (ObjUtil.notEqual(paper.getStatus(), ExamPaperStatusEnum.DRAFT.getStatus())) {
            throw exception(PAPER_NOT_DRAFT);
        }
        return paper;
    }

    @Override
    public ExamPaperDO validatePaperPublished(Long id) {
        ExamPaperDO paper = validatePaperExists(id);
        if (ObjUtil.notEqual(paper.getStatus(), ExamPaperStatusEnum.PUBLISHED.getStatus())) {
            throw exception(PAPER_NOT_PUBLISHED);
        }
        return paper;
    }

    // ========== 组卷 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer updatePaperCompose(ExamPaperComposeSaveReqVO updateReqVO) {
        // 1.1 校验存在，且为草稿
        Long id = updateReqVO.getId();
        validatePaperDraft(id);
        // 1.2 校验大题、规则、试题
        Map<Long, ExamQuestionDO> questionMap = questionService.getQuestionMap(
                convertSet(updateReqVO.getQuestions(), ExamPaperComposeSaveReqVO.Question::getQuestionId));
        validateComposeData(updateReqVO, questionMap);

        // 2. 更新试卷；按版本号更新，避免多人同时组卷时互相覆盖
        List<ExamPaperDO.Section> sections = new ArrayList<>();
        for (ExamPaperComposeSaveReqVO.Section section : updateReqVO.getSections()) {
            sections.add(new ExamPaperDO.Section().setKey(section.getKey()).setTitle(section.getTitle())
                    .setMode(section.getMode()).setSort(sections.size() + 1));
        }
        List<ExamPaperRuleDO> rules = buildRuleList(id, updateReqVO.getRules());
        List<ExamPaperQuestionDO> questions = buildQuestionList(id, updateReqVO.getQuestions(), questionMap);
        ExamPaperDO updateObj = new ExamPaperDO().setSections(sections).setVersion(updateReqVO.getVersion() + 1);
        fillPaperSummary(updateObj, sections, rules, questions, questionMap);
        // TODO @AI：这个上限暂时不搞；
        if (updateObj.getQuestionCount() > MAX_QUESTION_COUNT) {
            throw exception(PAPER_QUESTION_INVALID, StrUtil.format("总题数不能超过 {}", MAX_QUESTION_COUNT));
        }
        // TODO @AI：这个上限暂时不搞；
        if (updateObj.getTotalScore().compareTo(MAX_TOTAL_SCORE) > 0) {
            throw exception(PAPER_QUESTION_INVALID, "试卷总分超出上限");
        }
        if (paperMapper.updateByIdAndStatusAndVersion(id, ExamPaperStatusEnum.DRAFT.getStatus(),
                updateReqVO.getVersion(), updateObj) == 0) {
            throw exception(PAPER_VERSION_CONFLICT);
        }

        // 3. 重建规则与试题
        paperRuleMapper.deleteListByPaperId(id);
        paperQuestionMapper.deleteListByPaperId(id);
        if (CollUtil.isNotEmpty(rules)) {
            paperRuleMapper.insertBatch(rules);
        }
        if (CollUtil.isNotEmpty(questions)) {
            paperQuestionMapper.insertBatch(questions);
        }
        return updateObj.getVersion();
    }

    /**
     * 校验组卷数据：大题、抽题规则、固定试题；固定试题覆写的判分规则，会按题型规范化后写回
     *
     * @param reqVO 组卷数据
     * @param questionMap 固定试题对应的试题 Map
     */
    @VisibleForTesting
    void validateComposeData(ExamPaperComposeSaveReqVO reqVO, Map<Long, ExamQuestionDO> questionMap) {
        // 1. 大题标识唯一；大题只能是固定、随机中的一种
        Map<String, Integer> sectionModeMap = new HashMap<>();
        for (ExamPaperComposeSaveReqVO.Section section : reqVO.getSections()) {
            if (ObjUtil.equal(section.getMode(), ExamPaperModeEnum.MIXED.getMode())) {
                throw exception(PAPER_SECTION_INVALID, "大题只支持固定或随机出题");
            }
            if (sectionModeMap.put(section.getKey(), section.getMode()) != null) {
                throw exception(PAPER_SECTION_INVALID, "大题标识重复");
            }
        }
        // 2. 规则必须在随机大题下，且关联题库存在并启用
        Map<Long, ExamBankDO> bankMap = bankService.getBankMap(
                convertSet(reqVO.getRules(), ExamPaperComposeSaveReqVO.Rule::getBankId));
        for (ExamPaperComposeSaveReqVO.Rule rule : reqVO.getRules()) {
            if (ObjUtil.notEqual(sectionModeMap.get(rule.getSectionKey()), ExamPaperModeEnum.RANDOM.getMode())) {
                throw exception(PAPER_SECTION_INVALID, "抽题规则必须在随机大题下");
            }
            ExamBankDO bank = bankMap.get(rule.getBankId());
            // TODO @AI：!CommonStatusEnum.isEnable(；
            if (bank == null || !CommonStatusEnum.isEnable(bank.getStatus())) {
                throw exception(PAPER_QUESTION_INVALID, "抽题规则关联的题库不存在或已停用");
            }
            // TODO @AI：validator。
            if (rule.getDifficulty() != null && ObjUtil.notEqual(rule.getDifficulty(), ExamPaperRuleDO.DIFFICULTY_UNLIMITED)
                    && !ArrayUtil.contains(ExamQuestionDifficultyEnum.ARRAYS, rule.getDifficulty())) {
                throw exception(PAPER_QUESTION_INVALID, "抽题规则的难度不正确");
            }
        }
        // 3. 规则的知识点存在并启用；同一知识点只校验一次
        for (Long knowledgeId : convertSet(reqVO.getRules(), ExamPaperComposeSaveReqVO.Rule::getKnowledgeId)) {
            if (knowledgeId != null && ObjUtil.notEqual(knowledgeId, ExamQuestionDO.KNOWLEDGE_ID_NONE)) {
                categoryService.validateCategory(knowledgeId, ExamCategoryTypeEnum.KNOWLEDGE.getType());
            }
        }
        // 4. 试题必须在固定大题下，存在且不重复
        Set<Long> questionIds = new HashSet<>();
        for (ExamPaperComposeSaveReqVO.Question question : reqVO.getQuestions()) {
            if (ObjUtil.notEqual(sectionModeMap.get(question.getSectionKey()), ExamPaperModeEnum.FIXED.getMode())) {
                throw exception(PAPER_SECTION_INVALID, "固定试题必须在固定大题下");
            }
            if (!questionIds.add(question.getQuestionId())) {
                throw exception(PAPER_QUESTION_INVALID, "试题重复");
            }
            ExamQuestionDO latest = questionMap.get(question.getQuestionId());
            if (latest == null) {
                throw exception(PAPER_QUESTION_INVALID, "试题不存在或已删除");
            }
            // 覆写的判分规则：按原题题型规范化并校验，避免写入不适用的字段或非法枚举
            if (question.getScoreRule() != null) {
                ExamQuestionDO.ScoreRule scoreRule = ExamQuestionUtils.normalizeScoreRule(
                        latest.getType(), question.getScoreRule());
                List<String> errors = ExamQuestionUtils.validateScoreRule(
                        latest.getType(), scoreRule, latest.getStandardAnswer());
                if (CollUtil.isNotEmpty(errors)) {
                    throw exception(PAPER_QUESTION_INVALID, String.join("；", errors));
                }
                question.setScoreRule(scoreRule);
            }
        }
    }

    /**
     * 构建抽题规则列表；知识点、难度为空时，表示不限
     *
     * @param paperId 试卷编号；试算余量时为空
     * @param rules 抽题规则
     * @return 抽题规则列表
     */
    private List<ExamPaperRuleDO> buildRuleList(Long paperId, List<ExamPaperComposeSaveReqVO.Rule> rules) {
        List<ExamPaperRuleDO> result = new ArrayList<>();
        for (ExamPaperComposeSaveReqVO.Rule rule : rules) {
            result.add(BeanUtils.toBean(rule, ExamPaperRuleDO.class).setPaperId(paperId)
                    .setKnowledgeId(ObjUtil.defaultIfNull(rule.getKnowledgeId(), ExamQuestionDO.KNOWLEDGE_ID_NONE))
                    .setDifficulty(ObjUtil.defaultIfNull(rule.getDifficulty(), ExamPaperRuleDO.DIFFICULTY_UNLIMITED))
                    .setSort(result.size() + 1));
        }
        return result;
    }

    /**
     * 构建固定试题列表
     *
     * @param paperId 试卷编号
     * @param questions 固定试题
     * @param questionMap 固定试题对应的试题 Map
     * @return 试卷试题列表
     */
    private List<ExamPaperQuestionDO> buildQuestionList(Long paperId, List<ExamPaperComposeSaveReqVO.Question> questions,
                                                        Map<Long, ExamQuestionDO> questionMap) {
        List<ExamPaperQuestionDO> result = new ArrayList<>();
        for (ExamPaperComposeSaveReqVO.Question question : questions) {
            result.add(new ExamPaperQuestionDO().setPaperId(paperId).setSectionKey(question.getSectionKey())
                    .setRuleId(RULE_ID_FIXED).setQuestionId(question.getQuestionId())
                    .setQuestionType(questionMap.get(question.getQuestionId()).getType())
                    .setScore(question.getScore()).setScoreRule(question.getScoreRule()).setSort(result.size() + 1));
        }
        return result;
    }

    /**
     * 按规则与固定试题，重新计算试卷的模式、题数与分值，不信任前端传入的值
     */
    private void fillPaperSummary(ExamPaperDO paper, List<ExamPaperDO.Section> sections, List<ExamPaperRuleDO> rules,
                                  List<ExamPaperQuestionDO> questions, Map<Long, ExamQuestionDO> questionMap) {
        // 1. 模式
        Set<Integer> modes = convertSet(sections, ExamPaperDO.Section::getMode);
        paper.setMode(modes.size() > 1 ? ExamPaperModeEnum.MIXED.getMode()
                : CollUtil.isEmpty(modes) ? ExamPaperModeEnum.FIXED.getMode() : CollUtil.getFirst(modes));
        // 2. 题数与分值；随机抽取的简答题可能需要人工阅卷，不计入自动判分的满分
        int questionCount = questions.size();
        BigDecimal totalScore = BigDecimal.ZERO;
        BigDecimal objectiveScore = BigDecimal.ZERO;
        for (ExamPaperQuestionDO question : questions) {
            totalScore = totalScore.add(question.getScore());
            ExamQuestionDO.ScoreRule scoreRule = getScoreRule(question.getScoreRule(), questionMap.get(question.getQuestionId()));
            if (ExamQuestionUtils.isAutoMark(question.getQuestionType(), scoreRule)) {
                objectiveScore = objectiveScore.add(question.getScore());
            }
        }
        for (ExamPaperRuleDO rule : rules) {
            questionCount += rule.getQuestionCount();
            BigDecimal score = rule.getScore().multiply(BigDecimal.valueOf(rule.getQuestionCount()));
            totalScore = totalScore.add(score);
            if (ExamQuestionUtils.isAutoMark(rule.getQuestionType(), null)) {
                objectiveScore = objectiveScore.add(score);
            }
        }
        paper.setQuestionCount(questionCount).setTotalScore(totalScore).setObjectiveScore(objectiveScore);
    }

    /**
     * 获得生效的判分规则：优先使用试卷覆写的规则，否则使用试题的规则
     *
     * @param scoreRule 试卷覆写的判分规则
     * @param question 试题
     * @return 判分规则
     */
    private ExamQuestionDO.ScoreRule getScoreRule(ExamQuestionDO.ScoreRule scoreRule, ExamQuestionDO question) {
        return scoreRule != null || question == null ? scoreRule : question.getScoreRule();
    }

    @Override
    @Transactional(readOnly = true) // TODO @AI：为什么要标记 readOnly = true？如果是这样，后续要形成规范？
    public ExamPaperComposeRespVO getPaperCompose(Long id) {
        ExamPaperDO paper = paperMapper.selectById(id);
        if (paper == null) {
            return null;
        }
        // 1. 抽题规则
        List<ExamPaperRuleDO> rules = paperRuleMapper.selectListByPaperId(id);
        Map<Long, ExamBankDO> bankMap = bankService.getBankMap(convertSet(rules, ExamPaperRuleDO::getBankId));
        Map<Long, ExamCategoryDO> knowledgeMap = categoryService.getCategoryMap(
                convertSet(rules, ExamPaperRuleDO::getKnowledgeId));
        List<ExamPaperComposeRespVO.Rule> ruleVOs = BeanUtils.toBean(rules, ExamPaperComposeRespVO.Rule.class, rule -> {
            MapUtils.findAndThen(bankMap, rule.getBankId(), bank -> rule.setBankName(bank.getName()));
            MapUtils.findAndThen(knowledgeMap, rule.getKnowledgeId(),
                    knowledge -> rule.setKnowledgeName(knowledge.getName()));
        });
        // 2. 固定试题；已发布的试卷，展示冻结的题干
        List<ExamPaperQuestionDO> questions = paperQuestionMapper.selectFixedListByPaperId(id);
        Map<Long, ExamQuestionDO> questionMap = questionService.getQuestionMap(
                convertSet(questions, ExamPaperQuestionDO::getQuestionId));
        List<ExamPaperComposeRespVO.Question> questionVOs = convertList(questions, item -> {
            ExamQuestionDO question = questionMap.get(item.getQuestionId());
            ExamQuestionDO.Snapshot snapshot = item.getSnapshot();
            String stem = snapshot != null ? snapshot.getStem() : question != null ? question.getStem() : null;
            Integer questionType = snapshot != null ? snapshot.getType()
                    : question != null ? question.getType() : item.getQuestionType();
            return new ExamPaperComposeRespVO.Question().setSectionKey(item.getSectionKey())
                    .setQuestionId(item.getQuestionId()).setQuestionType(questionType)
                    .setStemText(ExamHtmlUtils.toSummary(stem)).setScore(item.getScore())
                    .setScoreRule(item.getScoreRule())
                    .setDefaultScoreRule(question != null ? question.getScoreRule() : null)
                    .setDifficulty(question != null ? question.getDifficulty() : null)
                    .setValid(snapshot != null || isQuestionValid(question));
        });
        return new ExamPaperComposeRespVO().setPaper(BeanUtils.toBean(paper, ExamPaperRespVO.class))
                .setSections(CollUtil.emptyIfNull(paper.getSections())).setRules(ruleVOs).setQuestions(questionVOs);
    }

    /**
     * 判断试题是否可用：存在且启用
     *
     * @param question 试题
     * @return 是否可用
     */
    private boolean isQuestionValid(ExamQuestionDO question) {
        return question != null && CommonStatusEnum.isEnable(question.getStatus());
    }

    @Override
    public List<ExamPaperRuleStockRespVO> getPaperRuleStockList(ExamPaperRuleStockReqVO reqVO) {
        // 1. 查询每条规则的原始题池
        List<ExamPaperRuleDO> rules = buildRuleList(null, reqVO.getRules());
        List<Set<Long>> rawPools = getRulePools(rules, Collections.emptyList());

        // 2. 去掉固定试题后，计算规则之间去重的可用题量
        List<Set<Long>> pools = new ArrayList<>(rawPools.size());
        for (Set<Long> rawPool : rawPools) {
            Set<Long> pool = new HashSet<>(rawPool);
            if (CollUtil.isNotEmpty(reqVO.getQuestionIds())) {
                reqVO.getQuestionIds().forEach(pool::remove);
            }
            pools.add(pool);
        }
        List<Integer> availableCounts = ExamPaperUtils.getAvailableCounts(pools,
                convertList(rules, ExamPaperRuleDO::getQuestionCount));

        // 3. 拼接结果
        List<ExamPaperRuleStockRespVO> result = new ArrayList<>();
        for (int i = 0; i < rules.size(); i++) {
            result.add(new ExamPaperRuleStockRespVO(rawPools.get(i).size(), availableCounts.get(i),
                    availableCounts.get(i) >= rules.get(i).getQuestionCount()));
        }
        return result;
    }

    /**
     * 查询每条规则的题池，去掉固定试题
     */
    private List<Set<Long>> getRulePools(List<ExamPaperRuleDO> rules, Collection<Long> fixedIds) {
        List<Set<Long>> pools = new ArrayList<>();
        for (ExamPaperRuleDO rule : rules) {
            // TODO @AI：questionService.getEnableQuestionIdListByRule(rule.getBankId(),
            //                    rule.getQuestionType(), rule.getKnowledgeId(), rule.getDifficulty())) 是不是独立查询后，再去 convert；
            Set<Long> pool = new HashSet<>(questionService.getEnableQuestionIdListByRule(rule.getBankId(),
                    rule.getQuestionType(), rule.getKnowledgeId(), rule.getDifficulty()));
            if (CollUtil.isNotEmpty(fixedIds)) {
                fixedIds.forEach(pool::remove);
            }
            pools.add(pool);
        }
        return pools;
    }

    // ========== 发布与复制 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void publishPaper(Long id, Integer version) {
        // 1. 先按状态与版本号更新，与组卷保存互斥，避免发布后又被旧的保存覆盖
        ExamPaperDO paper = validatePaperDraft(id);
        if (paperMapper.updateByIdAndStatusAndVersion(id, ExamPaperStatusEnum.DRAFT.getStatus(), version,
                new ExamPaperDO().setStatus(ExamPaperStatusEnum.PUBLISHED.getStatus())
                        .setPublishTime(LocalDateTime.now()).setVersion(version + 1)) == 0) {
            throw exception(PAPER_VERSION_CONFLICT);
        }

        // 2. 校验大题、固定试题、抽题规则；失败时整体回滚
        List<ExamPaperRuleDO> rules = paperRuleMapper.selectListByPaperId(id);
        List<ExamPaperQuestionDO> questions = paperQuestionMapper.selectFixedListByPaperId(id);
        validateSectionNotEmpty(paper.getSections(), rules, questions);
        Map<Long, ExamQuestionDO> questionMap = questionService.getQuestionMap(
                convertSet(questions, ExamPaperQuestionDO::getQuestionId));
        validateFixedQuestions(questions, questionMap);
        validateRuleBanks(convertSet(rules, ExamPaperRuleDO::getBankId));
        List<Set<Long>> pools = getRulePools(rules, convertSet(questions, ExamPaperQuestionDO::getQuestionId));
        validateRules(rules, pools);

        // 3. 冻结固定试题的快照，并同步最新题型（避免草稿组卷后原题变更题型导致分裂）
        List<Long> typeChangedIds = new ArrayList<>();
        questions.forEach(question -> {
            ExamQuestionDO latest = questionMap.get(question.getQuestionId());
            if (ObjUtil.notEqual(question.getQuestionType(), latest.getType())) {
                question.setQuestionType(latest.getType()).setScoreRule(null);
                typeChangedIds.add(question.getId());
            }
            question.setSnapshot(buildSnapshot(latest, question.getScoreRule()));
        });
        if (CollUtil.isNotEmpty(questions)) {
            paperQuestionMapper.updateBatch(convertList(questions, question -> new ExamPaperQuestionDO()
                    .setId(question.getId()).setQuestionType(question.getQuestionType())
                    .setSnapshot(question.getSnapshot())));
            paperQuestionMapper.updateScoreRuleNullByIds(typeChangedIds);
        }
        // 4. 冻结随机候选题的快照，避免发布后停用、删除、修改试题影响抽题
        for (int i = 0; i < rules.size(); i++) {
            createRulePoolQuestions(id, rules.get(i), pools.get(i));
        }

        // 5. 重新计算题数与分值；试题可能在组卷之后被修改
        ExamPaperDO updateObj = new ExamPaperDO().setId(id);
        fillPaperSummary(updateObj, paper.getSections(), rules, questions, questionMap);
        if (updateObj.getQuestionCount() > MAX_QUESTION_COUNT) {
            throw exception(PAPER_QUESTION_INVALID, StrUtil.format("总题数不能超过 {}", MAX_QUESTION_COUNT));
        }
        paperMapper.updateById(updateObj);
    }

    /**
     * 校验试卷至少有 1 个大题，且每个大题都有固定试题或抽题规则
     *
     * @param sections 大题列表
     * @param rules 抽题规则列表
     * @param questions 固定试题列表
     */
    @VisibleForTesting
    void validateSectionNotEmpty(List<ExamPaperDO.Section> sections, List<ExamPaperRuleDO> rules,
                                         List<ExamPaperQuestionDO> questions) {
        if (CollUtil.isEmpty(sections)) {
            throw exception(PAPER_EMPTY);
        }
        Set<String> sectionKeys = convertSet(rules, ExamPaperRuleDO::getSectionKey);
        sectionKeys.addAll(convertSet(questions, ExamPaperQuestionDO::getSectionKey));
        for (ExamPaperDO.Section section : sections) {
            if (!sectionKeys.contains(section.getKey())) {
                throw exception(PAPER_SECTION_INVALID, StrUtil.format("【{}】没有试题", section.getTitle()));
            }
        }
    }

    /**
     * 校验固定试题：原题必须启用；开启关键词初评的简答题，原题必须配置关键词
     *
     * @param questions 固定试题列表
     * @param questionMap 固定试题对应的最新试题 Map
     */
    @VisibleForTesting
    void validateFixedQuestions(List<ExamPaperQuestionDO> questions, Map<Long, ExamQuestionDO> questionMap) {
        for (int i = 0; i < questions.size(); i++) {
            ExamPaperQuestionDO question = questions.get(i);
            ExamQuestionDO latest = questionMap.get(question.getQuestionId());
            if (!isQuestionValid(latest)) {
                throw exception(PAPER_QUESTION_INVALID, StrUtil.format("第 {} 道固定试题已停用或删除", i + 1));
            }
            ExamQuestionDO.ScoreRule overrideRule = ObjUtil.equal(question.getQuestionType(), latest.getType())
                    ? question.getScoreRule() : null;
            ExamQuestionDO.ScoreRule rule = ObjUtil.defaultIfNull(overrideRule, latest.getScoreRule());
            if (rule != null && Boolean.TRUE.equals(rule.getKeywordAutoScore())
                    && (latest.getStandardAnswer() == null || CollUtil.isEmpty(latest.getStandardAnswer().getKeywords()))) {
                throw exception(PAPER_QUESTION_INVALID,
                        StrUtil.format("第 {} 道固定简答题开启关键词自动判分时，原题必须配置关键词", i + 1));
            }
        }
    }

    /**
     * 校验每条抽题规则的可用题量充足；规则之间的题池去重计算
     *
     * @param rules 抽题规则列表
     * @param pools 每条规则的题池
     */
    @VisibleForTesting
    void validateRules(List<ExamPaperRuleDO> rules, List<Set<Long>> pools) {
        List<Integer> availableCounts = ExamPaperUtils.getAvailableCounts(pools,
                convertList(rules, ExamPaperRuleDO::getQuestionCount));
        List<String> errors = new ArrayList<>();
        for (int i = 0; i < rules.size(); i++) {
            int lackCount = rules.get(i).getQuestionCount() - availableCounts.get(i);
            if (lackCount > 0) {
                errors.add(StrUtil.format("第 {} 条规则还差 {} 题", i + 1, lackCount));
            }
        }
        if (CollUtil.isNotEmpty(errors)) {
            throw exception(PAPER_RULE_NOT_ENOUGH, String.join("；", errors));
        }
    }

    /**
     * 冻结抽题规则的随机候选题：写入题池中每道试题的快照
     *
     * @param paperId 试卷编号
     * @param rule 抽题规则
     * @param pool 规则的题池
     */
    private void createRulePoolQuestions(Long paperId, ExamPaperRuleDO rule, Set<Long> pool) {
        // 分批读取与写入，避免题池较大时占用过多内存
        // TODO @AI：一般来说，不会这么大吧？是不是有点过度了？！
        for (List<Long> questionIds : CollUtil.split(CollUtil.sort(pool, Long::compareTo), INSERT_BATCH_SIZE)) {
            paperQuestionMapper.insertBatch(convertList(questionService.getQuestionList(questionIds),
                    question -> new ExamPaperQuestionDO().setPaperId(paperId).setSectionKey(rule.getSectionKey())
                            .setRuleId(rule.getId()).setQuestionId(question.getId()).setQuestionType(question.getType())
                            .setScore(rule.getScore()).setSort(0).setSnapshot(buildSnapshot(question, null))));
        }
    }

    /**
     * 构建试题快照
     *
     * @param question 试题
     * @param scoreRule 试卷覆写的判分规则；为空时使用试题的规则
     * @return 试题快照
     */
    private ExamQuestionDO.Snapshot buildSnapshot(ExamQuestionDO question, ExamQuestionDO.ScoreRule scoreRule) {
        return new ExamQuestionDO.Snapshot().setType(question.getType()).setStem(question.getStem())
                .setOptions(question.getOptions()).setStandardAnswer(question.getStandardAnswer())
                .setScoreRule(getScoreRule(scoreRule, question)).setAnalysis(question.getAnalysis())
                .setAllowAttachment(question.getAllowAttachment());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ExamPaperCopyRespVO copyPaper(Long id) {
        // 1. 校验存在，并查询规则与固定试题
        ExamPaperDO paper = validatePaperExists(id);
        List<ExamPaperRuleDO> rules = paperRuleMapper.selectListByPaperId(id);
        List<ExamPaperQuestionDO> questions = paperQuestionMapper.selectFixedListByPaperId(id);

        // 2. 复制试卷
        String name = StrUtil.subPre(paper.getName(), NAME_MAX_LENGTH - COPY_NAME_SUFFIX.length()) + COPY_NAME_SUFFIX;
        ExamPaperDO newPaper = new ExamPaperDO().setCategoryId(paper.getCategoryId()).setName(name)
                .setMode(paper.getMode()).setTotalScore(paper.getTotalScore())
                .setObjectiveScore(paper.getObjectiveScore()).setQuestionCount(paper.getQuestionCount())
                .setSuggestMinutes(paper.getSuggestMinutes()).setSections(paper.getSections())
                .setStatus(ExamPaperStatusEnum.DRAFT.getStatus()).setVersion(0)
                .setRemark(paper.getRemark());
        paperMapper.insert(newPaper);

        // 3. 复制规则与固定试题；不复制快照与随机候选题，新的草稿使用题库中最新的内容
        if (CollUtil.isNotEmpty(rules)) {
            paperRuleMapper.insertBatch(convertList(rules, rule -> new ExamPaperRuleDO().setPaperId(newPaper.getId())
                    .setSectionKey(rule.getSectionKey()).setBankId(rule.getBankId())
                    .setKnowledgeId(rule.getKnowledgeId()).setQuestionType(rule.getQuestionType())
                    .setDifficulty(rule.getDifficulty()).setQuestionCount(rule.getQuestionCount())
                    .setScore(rule.getScore()).setSort(rule.getSort())));
        }
        if (CollUtil.isNotEmpty(questions)) {
            paperQuestionMapper.insertBatch(convertList(questions, question -> new ExamPaperQuestionDO()
                    .setPaperId(newPaper.getId()).setSectionKey(question.getSectionKey()).setRuleId(RULE_ID_FIXED)
                    .setQuestionId(question.getQuestionId()).setQuestionType(question.getQuestionType())
                    .setScore(question.getScore()).setScoreRule(question.getScoreRule()).setSort(question.getSort())));
        }

        // 4. 返回已停用或已删除的试题
        Map<Long, ExamQuestionDO> questionMap = questionService.getQuestionMap(
                convertSet(questions, ExamPaperQuestionDO::getQuestionId));
        List<Long> invalidIds = convertList(questions, ExamPaperQuestionDO::getQuestionId,
                question -> !isQuestionValid(questionMap.get(question.getQuestionId())));
        return new ExamPaperCopyRespVO().setId(newPaper.getId()).setInvalidQuestionIds(invalidIds);
    }

    // ========== 预览与抽题 ==========

    @Override
    @Transactional(readOnly = true)
    public ExamPaperPreviewRespVO getPaperPreview(Long id, Long seed, Boolean withAnswer) {
        // 1. 校验存在，并按种子抽题；未指定种子时随机生成
        ExamPaperDO paper = validatePaperExists(id);
        long drawSeed = seed != null ? seed : RandomUtil.randomInt(100000, 1000000);
        Map<String, List<ExamPaperQuestionDO>> questionMap = convertMultiMap(
                drawPaperQuestionList(paper, drawSeed), ExamPaperQuestionDO::getSectionKey);

        // 2. 按大题顺序拼接
        List<ExamPaperPreviewRespVO.Section> sections = new ArrayList<>();
        int sort = 0;
        for (ExamPaperDO.Section section : CollUtil.emptyIfNull(paper.getSections())) {
            List<ExamPaperPreviewRespVO.Question> questions = new ArrayList<>();
            for (ExamPaperQuestionDO item : questionMap.getOrDefault(section.getKey(), Collections.emptyList())) {
                questions.add(buildPreviewQuestion(item, ++sort, Boolean.TRUE.equals(withAnswer)));
            }
            sections.add(new ExamPaperPreviewRespVO.Section().setTitle(section.getTitle()).setQuestions(questions));
        }
        return new ExamPaperPreviewRespVO().setId(id).setName(paper.getName()).setStatus(paper.getStatus())
                .setRemark(paper.getRemark()).setSeed(drawSeed).setTotalScore(paper.getTotalScore())
                .setSuggestMinutes(paper.getSuggestMinutes()).setSections(sections);
    }

    /**
     * 校验抽题规则关联的题库存在并启用
     *
     * @param bankIds 题库编号集合
     */
    @VisibleForTesting
    void validateRuleBanks(Set<Long> bankIds) {
        if (CollUtil.isEmpty(bankIds)) {
            return;
        }
        Map<Long, ExamBankDO> bankMap = bankService.getBankMap(bankIds);
        for (Long bankId : bankIds) {
            ExamBankDO bank = bankMap.get(bankId);
            // TODO @AI：disable；
            if (bank == null || !CommonStatusEnum.isEnable(bank.getStatus())) {
                throw exception(PAPER_QUESTION_INVALID, "抽题规则关联的题库不存在或已停用");
            }
        }
    }

    /**
     * 构建预览的试题
     *
     * @param item 试卷试题，需要包含快照
     * @param sort 题号
     * @param withAnswer 是否包含答案、判分规则与解析
     * @return 预览的试题
     */
    private ExamPaperPreviewRespVO.Question buildPreviewQuestion(ExamPaperQuestionDO item, int sort,
                                                                 boolean withAnswer) {
        ExamQuestionDO.Snapshot snapshot = item.getSnapshot();
        ExamPaperPreviewRespVO.Question question = new ExamPaperPreviewRespVO.Question()
                .setQuestionId(item.getQuestionId()).setSort(sort).setType(snapshot.getType())
                .setScore(item.getScore()).setStem(snapshot.getStem()).setOptions(snapshot.getOptions())
                .setAllowAttachment(snapshot.getAllowAttachment());
        if (withAnswer) {
            question.setStandardAnswer(snapshot.getStandardAnswer()).setScoreRule(snapshot.getScoreRule())
                    .setAnalysis(snapshot.getAnalysis());
        }
        return question;
    }

    @Override
    public List<ExamPaperQuestionDO> drawPaperQuestionList(ExamPaperDO paper, long seed) {
        // 1. 抽题：草稿使用题库中最新的内容，已发布使用冻结的候选题
        List<ExamPaperQuestionDO> questions;
        if (ObjUtil.equal(paper.getStatus(), ExamPaperStatusEnum.DRAFT.getStatus())) {
            List<ExamPaperRuleDO> rules = paperRuleMapper.selectListByPaperId(paper.getId());
            questions = drawDraftQuestionList(paper.getId(), rules, seed);
        } else {
            questions = drawFrozenQuestionList(paper.getId(), seed);
        }

        // 2. 按大题顺序排列；大题内的顺序，由抽题结果决定
        Map<String, List<ExamPaperQuestionDO>> questionMap = convertMultiMap(
                questions, ExamPaperQuestionDO::getSectionKey);
        List<ExamPaperQuestionDO> result = new ArrayList<>();
        for (ExamPaperDO.Section section : CollUtil.emptyIfNull(paper.getSections())) {
            result.addAll(questionMap.getOrDefault(section.getKey(), Collections.emptyList()));
        }
        return result;
    }

    /**
     * 已发布的试卷：从冻结的候选题中抽题；优先复用内存缓存，避免高并发开考重复扫描大快照
     */
    private List<ExamPaperQuestionDO> drawFrozenQuestionList(Long paperId, long seed) {
        FrozenPaperCache cached = getFrozenPaperCache(paperId);
        List<ExamPaperRuleDO> rules = cached.rules;
        Map<Long, List<ExamPaperQuestionDO>> ruleMap = cached.ruleQuestionMap;
        List<ExamPaperQuestionDO> selected = new ArrayList<>(
                ruleMap.getOrDefault(RULE_ID_FIXED, Collections.emptyList()));
        if (CollUtil.isEmpty(rules)) {
            return selected;
        }
        List<List<Long>> drawIds = drawQuestionIds(rules, convertList(rules, rule -> convertList(
                ruleMap.getOrDefault(rule.getId(), Collections.emptyList()), ExamPaperQuestionDO::getQuestionId)),
                convertSet(selected, ExamPaperQuestionDO::getQuestionId), seed);
        for (int i = 0; i < rules.size(); i++) {
            Map<Long, ExamPaperQuestionDO> poolMap = convertMap(
                    ruleMap.get(rules.get(i).getId()), ExamPaperQuestionDO::getQuestionId);
            selected.addAll(convertList(drawIds.get(i), poolMap::get));
        }
        return selected;
    }

    /**
     * 获得已发布试卷的冻结抽题缓存；缓存加载失败时，直接查询数据库
     *
     * @param paperId 试卷编号
     * @return 冻结抽题缓存
     */
    // TODO @AI：看看是不是不用缓存？是大家做了，还是我们 yy 出来的？！
    private FrozenPaperCache getFrozenPaperCache(Long paperId) {
        String key = buildFrozenCacheKey(paperId);
        try {
            return frozenPaperCache.get(key, () -> loadFrozenPaperCache(paperId));
        } catch (Exception ex) {
            return loadFrozenPaperCache(paperId);
        }
    }

    /**
     * 从数据库加载已发布试卷的抽题规则与冻结试题，按规则编号分组
     *
     * @param paperId 试卷编号
     * @return 冻结抽题缓存
     */
    private FrozenPaperCache loadFrozenPaperCache(Long paperId) {
        List<ExamPaperRuleDO> rules = paperRuleMapper.selectListByPaperId(paperId);
        List<ExamPaperQuestionDO> questions = paperQuestionMapper.selectList(
                ExamPaperQuestionDO::getPaperId, paperId);
        questions.sort((a, b) -> {
            int sortCmp = Integer.compare(ObjUtil.defaultIfNull(a.getSort(), 0),
                    ObjUtil.defaultIfNull(b.getSort(), 0));
            return sortCmp != 0 ? sortCmp : Long.compare(a.getId(), b.getId());
        });
        Map<Long, List<ExamPaperQuestionDO>> ruleQuestionMap = convertMultiMap(
                questions, ExamPaperQuestionDO::getRuleId);
        return new FrozenPaperCache(rules, ruleQuestionMap);
    }

    /**
     * 构建冻结抽题缓存的 Key：按租户与试卷编号隔离
     *
     * @param paperId 试卷编号
     * @return 缓存 Key
     */
    private String buildFrozenCacheKey(Long paperId) {
        Long tenantId = TenantContextHolder.getTenantId();
        return (tenantId != null ? tenantId : 0L) + ":" + paperId;
    }

    /**
     * 已发布试卷的冻结抽题缓存
     */
    private static final class FrozenPaperCache {

        /**
         * 抽题规则列表
         */
        private final List<ExamPaperRuleDO> rules;
        /**
         * 冻结试题，按规则编号分组；固定试题的规则编号为 {@link ExamPaperQuestionMapper#RULE_ID_FIXED}
         */
        private final Map<Long, List<ExamPaperQuestionDO>> ruleQuestionMap;

        private FrozenPaperCache(List<ExamPaperRuleDO> rules,
                                 Map<Long, List<ExamPaperQuestionDO>> ruleQuestionMap) {
            this.rules = rules;
            this.ruleQuestionMap = ruleQuestionMap;
        }
    }

    /**
     * 草稿：使用题库中最新的试题内容，忽略已停用或已删除的试题，只用于预览
     */
    private List<ExamPaperQuestionDO> drawDraftQuestionList(Long paperId, List<ExamPaperRuleDO> rules, long seed) {
        // 1. 固定试题
        List<ExamPaperQuestionDO> fixedQuestions = paperQuestionMapper.selectFixedListByPaperId(paperId);
        Set<Long> fixedIds = convertSet(fixedQuestions, ExamPaperQuestionDO::getQuestionId);
        Map<Long, ExamQuestionDO> questionMap = questionService.getQuestionMap(fixedIds);
        List<ExamPaperQuestionDO> result = filterList(fixedQuestions,
                question -> isQuestionValid(questionMap.get(question.getQuestionId())));
        result.forEach(question -> question.setSnapshot(
                buildSnapshot(questionMap.get(question.getQuestionId()), question.getScoreRule())));
        // 2. 随机试题
        List<List<Long>> drawIds = drawQuestionIds(rules, getRulePools(rules, fixedIds), fixedIds, seed);
        for (int i = 0; i < rules.size(); i++) {
            ExamPaperRuleDO rule = rules.get(i);
            Map<Long, ExamQuestionDO> drawMap = questionService.getQuestionMap(drawIds.get(i));
            for (Long questionId : drawIds.get(i)) {
                ExamQuestionDO question = drawMap.get(questionId);
                if (question == null) {
                    continue;
                }
                result.add(new ExamPaperQuestionDO().setPaperId(paperId)
                        .setSectionKey(rule.getSectionKey()).setRuleId(rule.getId()).setQuestionId(questionId)
                        .setQuestionType(rule.getQuestionType()).setScore(rule.getScore())
                        .setSnapshot(buildSnapshot(question, null)));
            }
        }
        return result;
    }

    /**
     * 按种子从每条规则的题池中抽题；题量不足时抛出异常
     *
     * @param rules 抽题规则列表
     * @param pools 每条规则的题池
     * @param fixedIds 固定试题编号，不参与抽题
     * @param seed 随机种子
     * @return 每条规则抽中的试题编号
     */
    private List<List<Long>> drawQuestionIds(List<ExamPaperRuleDO> rules, List<? extends Collection<Long>> pools,
                                             Set<Long> fixedIds, long seed) {
        List<List<Long>> result = ExamPaperUtils.draw(pools,
                convertList(rules, ExamPaperRuleDO::getQuestionCount), fixedIds, seed);
        if (result == null) {
            throw exception(PAPER_RULE_NOT_ENOUGH, "请调整抽题规则或补充试题");
        }
        return result;
    }

    // ========== 查询 ==========

    @Override
    public ExamPaperDO getPaper(Long id) {
        return paperMapper.selectById(id);
    }

    @Override
    public PageResult<ExamPaperDO> getPaperPage(ExamPaperPageReqVO pageReqVO) {
        Set<Long> categoryIds = pageReqVO.getCategoryId() == null ? null
                : categoryService.getCategoryIdsWithChildren(pageReqVO.getCategoryId());
        return paperMapper.selectPage(pageReqVO, categoryIds);
    }

    @Override
    public List<ExamPaperDO> getPublishedPaperList() {
        return paperMapper.selectListByStatus(ExamPaperStatusEnum.PUBLISHED.getStatus());
    }

    @Override
    public List<ExamPaperDO> getPaperList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return paperMapper.selectByIds(ids);
    }

    @Override
    public List<ExamBankDO> getPracticeBankListByPaperId(Long id) {
        // 题库来源：抽题规则的题库、固定试题所在的题库
        Set<Long> bankIds = convertSet(paperRuleMapper.selectListByPaperId(id), ExamPaperRuleDO::getBankId);
        Set<Long> questionIds = convertSet(paperQuestionMapper.selectFixedListByPaperId(id),
                ExamPaperQuestionDO::getQuestionId);
        bankIds.addAll(convertSet(questionService.getQuestionList(questionIds), ExamQuestionDO::getBankId));
        return filterList(bankService.getBankMap(bankIds).values(),
                bank -> Boolean.TRUE.equals(bank.getPracticeEnabled()) && CommonStatusEnum.isEnable(bank.getStatus()));
    }

    @Override
    public List<ExamPaperQuestionDO> getPaperQuestionList(Long id, Collection<Long> questionIds) {
        if (CollUtil.isEmpty(questionIds)) {
            return Collections.emptyList();
        }
        return paperQuestionMapper.selectListByPaperIdAndQuestionIds(id, questionIds);
    }

    @Override
    public Long getPaperCountByQuestionId(Long questionId) {
        return (long) paperQuestionMapper.selectPaperIdListByQuestionIds(Collections.singleton(questionId)).size();
    }

    @Override
    public Long getPaperRuleCountByBankId(Long bankId) {
        return paperRuleMapper.selectCountByBankId(bankId);
    }

    @Override
    public Map<Long, Long> getPaperRuleCountMapByKnowledgeIds(Collection<Long> knowledgeIds) {
        if (CollUtil.isEmpty(knowledgeIds)) {
            return Collections.emptyMap();
        }
        return paperRuleMapper.selectCountMapGroupByKnowledgeId(knowledgeIds);
    }

    @Override
    public Map<Long, Long> getPaperCountMapByCategoryIds(Collection<Long> categoryIds) {
        if (CollUtil.isEmpty(categoryIds)) {
            return Collections.emptyMap();
        }
        return paperMapper.selectCountMapGroupByCategoryId(categoryIds);
    }

}

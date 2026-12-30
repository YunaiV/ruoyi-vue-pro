package cn.iocoder.yudao.module.exam.service.paper;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.*;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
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
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import cn.iocoder.yudao.module.exam.util.ExamHtmlUtils;
import cn.iocoder.yudao.module.exam.util.ExamPaperUtils;
import cn.iocoder.yudao.module.exam.util.ExamQuestionUtils;
import com.google.common.annotations.VisibleForTesting;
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

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSetByFlatMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO.RULE_ID_FIXED;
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
     * 复制试卷时，名称追加的后缀
     */
    private static final String COPY_NAME_SUFFIX = " - 副本";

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
        paper.setCategoryId(ObjUtil.defaultIfNull(createReqVO.getCategoryId(), ExamPaperDO.CATEGORY_ID_NONE))
                .setMode(ExamPaperModeEnum.FIXED.getMode()).setStatus(ExamPaperStatusEnum.DRAFT.getStatus())
                .setTotalScore(BigDecimal.ZERO).setObjectiveScore(BigDecimal.ZERO).setQuestionCount(0)
                .setSections(new ArrayList<>());
        paperMapper.insert(paper);
        return paper.getId();
    }

    @Override
    public void updatePaper(ExamPaperSaveReqVO updateReqVO) {
        // 1.1 校验存在，且为草稿
        validatePaperDraft(updateReqVO.getId());
        // 1.2 校验分类；分类未变化时也校验，避免继续挂在已停用的分类下
        categoryService.validateCategory(updateReqVO.getCategoryId(), ExamCategoryTypeEnum.PAPER.getType());

        // 2. 更新
        ExamPaperDO updateObj = BeanUtils.toBean(updateReqVO, ExamPaperDO.class);
        updateObj.setCategoryId(ObjUtil.defaultIfNull(updateReqVO.getCategoryId(), ExamPaperDO.CATEGORY_ID_NONE));
        paperMapper.updateForSave(updateObj);
    }

    @Override
    public void updatePaperStatus(Long id, Integer status) {
        // 1. 校验状态：只支持已发布与已停用之间的切换；草稿只能通过发布变更状态，也不能切换回草稿
        ExamPaperDO paper = validatePaperExists(id);
        if (ObjUtil.equal(paper.getStatus(), ExamPaperStatusEnum.DRAFT.getStatus())
                || !CollUtil.contains(ExamPaperStatusEnum.RELEASED_STATUSES, status)) {
            throw exception(PAPER_STATUS_ERROR);
        }

        // 2. 更新
        ExamPaperDO updateObj = new ExamPaperDO().setId(id).setStatus(status);
        paperMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePaper(Long id) {
        // 1.1 校验存在
        validatePaperExists(id);
        // 1.2 校验没有被考试使用
        Long examCount = examService.getExamCountByPaperId(id);
        if (examCount > 0) {
            throw exception(PAPER_USED_BY_EXAM, examCount);
        }

        // 2. 删除
        paperMapper.deleteById(id);
        paperRuleMapper.deleteListByPaperId(id);
        paperQuestionMapper.deleteListByPaperId(id);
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
    public void updatePaperCompose(ExamPaperComposeSaveReqVO updateReqVO) {
        // 1.1 校验存在，且为草稿
        Long id = updateReqVO.getId();
        validatePaperDraft(id);
        // 1.2 校验大题、规则、试题
        Map<Long, ExamQuestionDO> questionMap = questionService.getQuestionMap(
                convertSet(updateReqVO.getQuestions(), ExamPaperComposeSaveReqVO.Question::getQuestionId));
        validateComposeData(updateReqVO, questionMap);

        // 2. 更新试卷的大题，以及按规则与固定试题重新计算的题数与分值
        List<ExamPaperDO.Section> sections = new ArrayList<>();
        for (ExamPaperComposeSaveReqVO.Section section : updateReqVO.getSections()) {
            sections.add(new ExamPaperDO.Section().setKey(section.getKey()).setTitle(section.getTitle())
                    .setMode(section.getMode()).setSort(sections.size() + 1));
        }
        List<ExamPaperRuleDO> rules = buildRuleList(id, updateReqVO.getRules());
        List<ExamPaperQuestionDO> questions = buildQuestionList(id, updateReqVO.getQuestions(), questionMap);
        ExamPaperDO updateObj = new ExamPaperDO().setId(id).setSections(sections);
        fillPaperSummary(updateObj, sections, rules, questions, questionMap);
        paperMapper.updateById(updateObj);

        // 3. 重建规则与试题
        paperRuleMapper.deleteListByPaperId(id);
        paperQuestionMapper.deleteListByPaperId(id);
        if (CollUtil.isNotEmpty(rules)) {
            paperRuleMapper.insertBatch(rules);
        }
        if (CollUtil.isNotEmpty(questions)) {
            paperQuestionMapper.insertBatch(questions);
        }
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
            if (bank == null || CommonStatusEnum.isDisable(bank.getStatus())) {
                throw exception(PAPER_QUESTION_INVALID, "抽题规则关联的题库不存在或已停用");
            }
        }
        // 3. 规则的知识点存在并启用；为空或 0 表示不限，不校验
        Set<Long> knowledgeIds = convertSet(reqVO.getRules(), ExamPaperComposeSaveReqVO.Rule::getKnowledgeId);
        categoryService.validateCategoryList(knowledgeIds, ExamCategoryTypeEnum.KNOWLEDGE.getType());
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
    public ExamPaperComposeRespVO getPaperCompose(Long id) {
        ExamPaperDO paper = paperMapper.selectById(id);
        if (paper == null) {
            return null;
        }
        // 1. 抽题规则
        List<ExamPaperRuleDO> rules = paperRuleMapper.selectListByPaperId(id);
        List<ExamPaperComposeRespVO.Rule> ruleVOs = BeanUtils.toBean(rules, ExamPaperComposeRespVO.Rule.class);
        // 2. 固定试题；已发布的试卷，展示冻结的题干
        List<ExamPaperQuestionDO> questions = paperQuestionMapper.selectListByPaperIdAndRuleId(id, RULE_ID_FIXED);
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
        List<ExamPaperRuleDO> rules = buildRuleList(null, reqVO.getRules());
        return buildRuleStockList(rules, CollUtil.emptyIfNull(reqVO.getQuestionIds()));
    }

    @Override
    public List<ExamPaperRuleStockRespVO> getPaperRuleStockListByPaperId(Long paperId) {
        List<ExamPaperRuleDO> rules = paperRuleMapper.selectListByPaperId(paperId);
        if (CollUtil.isEmpty(rules)) {
            return Collections.emptyList();
        }
        List<ExamPaperQuestionDO> questions = paperQuestionMapper.selectListByPaperIdAndRuleId(paperId, RULE_ID_FIXED);
        return buildRuleStockList(rules, convertSet(questions, ExamPaperQuestionDO::getQuestionId));
    }

    /**
     * 计算每条抽题规则的可用余量
     *
     * @param rules 抽题规则列表
     * @param fixedQuestionIds 固定试题编号集合
     * @return 可用余量列表，顺序与规则一致
     */
    private List<ExamPaperRuleStockRespVO> buildRuleStockList(List<ExamPaperRuleDO> rules,
                                                              Collection<Long> fixedQuestionIds) {
        // 1. 查询每条规则的原始题池
        List<Set<Long>> rawPools = getRulePools(rules, Collections.emptySet());

        // 2. 去掉固定试题后，计算规则之间去重的可用题量
        List<Set<Long>> pools = new ArrayList<>(rawPools.size());
        for (Set<Long> rawPool : rawPools) {
            Set<Long> pool = new HashSet<>(rawPool);
            pool.removeAll(fixedQuestionIds);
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
     * 查询每条规则的题池：题库中当前启用的试题，去掉固定试题
     */
    private List<Set<Long>> getRulePools(List<ExamPaperRuleDO> rules, Collection<Long> fixedIds) {
        List<Set<Long>> pools = new ArrayList<>();
        for (ExamPaperRuleDO rule : rules) {
            List<Long> questionIds = questionService.getEnableQuestionIdListByRule(rule.getBankId(),
                    rule.getQuestionType(), rule.getKnowledgeId(), rule.getDifficulty());
            Set<Long> pool = new HashSet<>(questionIds);
            pool.removeAll(fixedIds);
            pools.add(pool);
        }
        return pools;
    }

    // ========== 发布与复制 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void publishPaper(Long id) {
        // 1.1 校验存在，且为草稿
        ExamPaperDO paper = validatePaperDraft(id);
        // 1.2 校验大题、固定试题、抽题规则
        List<ExamPaperRuleDO> rules = paperRuleMapper.selectListByPaperId(id);
        List<ExamPaperQuestionDO> questions = paperQuestionMapper.selectListByPaperIdAndRuleId(id, RULE_ID_FIXED);
        validateSectionNotEmpty(paper.getSections(), rules, questions);
        Map<Long, ExamQuestionDO> questionMap = questionService.getQuestionMap(
                convertSet(questions, ExamPaperQuestionDO::getQuestionId));
        validateFixedQuestions(questions, questionMap);
        validateRuleBanks(convertSet(rules, ExamPaperRuleDO::getBankId));
        List<Set<Long>> pools = getRulePools(rules, convertSet(questions, ExamPaperQuestionDO::getQuestionId));
        validateRules(rules, pools);

        // 2. 冻结固定试题的快照
        questions.forEach(question -> question.setSnapshot(
                buildSnapshot(questionMap.get(question.getQuestionId()), question.getScoreRule())));
        if (CollUtil.isNotEmpty(questions)) {
            List<ExamPaperQuestionDO> updateList = convertList(questions, question -> new ExamPaperQuestionDO()
                    .setId(question.getId()).setSnapshot(question.getSnapshot()));
            paperQuestionMapper.updateBatch(updateList);
        }

        // 3. 发布，并重新计算题数与分值；试题可能在组卷之后被修改
        ExamPaperDO updateObj = new ExamPaperDO().setId(id).setStatus(ExamPaperStatusEnum.PUBLISHED.getStatus())
                .setPublishTime(LocalDateTime.now());
        fillPaperSummary(updateObj, paper.getSections(), rules, questions, questionMap);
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
     * 校验固定试题：原题必须启用、题型未变更；开启关键词初评的简答题，原题必须配置关键词；覆写的判分规则与原题的答案匹配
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
            if (ObjUtil.notEqual(question.getQuestionType(), latest.getType())) {
                throw exception(PAPER_QUESTION_INVALID, StrUtil.format("第 {} 道固定试题的题型已变更，请重新组卷", i + 1));
            }
            ExamQuestionDO.ScoreRule rule = ObjUtil.defaultIfNull(question.getScoreRule(), latest.getScoreRule());
            if (rule != null && Boolean.TRUE.equals(rule.getKeywordAutoScore())
                    && (latest.getStandardAnswer() == null || CollUtil.isEmpty(latest.getStandardAnswer().getKeywords()))) {
                throw exception(PAPER_QUESTION_INVALID,
                        StrUtil.format("第 {} 道固定简答题开启关键词自动判分时，原题必须配置关键词", i + 1));
            }
            // 组卷后原题可能增删空位、关键词，导致覆写的权重与答案不再对应
            if (question.getScoreRule() != null) {
                List<String> errors = ExamQuestionUtils.validateScoreRule(
                        latest.getType(), question.getScoreRule(), latest.getStandardAnswer());
                if (CollUtil.isNotEmpty(errors)) {
                    throw exception(PAPER_QUESTION_INVALID, StrUtil.format("第 {} 道固定试题的判分规则已失效，请重新设置：{}",
                            i + 1, String.join("；", errors)));
                }
            }
        }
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
            if (bank == null || CommonStatusEnum.isDisable(bank.getStatus())) {
                throw exception(PAPER_QUESTION_INVALID, "抽题规则关联的题库不存在或已停用");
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
     * 构建试题快照
     *
     * @param question 试题
     * @param scoreRule 试卷覆写的判分规则；为空时使用试题的规则
     * @return 试题快照
     */
    private ExamQuestionDO.Snapshot buildSnapshot(ExamQuestionDO question, ExamQuestionDO.ScoreRule scoreRule) {
        return new ExamQuestionDO.Snapshot().setType(question.getType()).setStem(question.getStem())
                .setOptions(question.getOptions()).setStandardAnswer(question.getStandardAnswer())
                .setScoreRule(getScoreRule(scoreRule, question)).setMediaConfig(question.getMediaConfig())
                .setAnalysis(question.getAnalysis()).setAllowAttachment(question.getAllowAttachment());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long copyPaper(Long id) {
        // 1. 校验存在，并查询规则与固定试题
        ExamPaperDO paper = validatePaperExists(id);
        List<ExamPaperRuleDO> rules = paperRuleMapper.selectListByPaperId(id);
        List<ExamPaperQuestionDO> questions = paperQuestionMapper.selectListByPaperIdAndRuleId(id, RULE_ID_FIXED);

        // 2. 复制试卷
        String name = StrUtil.subPre(paper.getName(), ExamPaperDO.NAME_MAX_LENGTH - COPY_NAME_SUFFIX.length())
                + COPY_NAME_SUFFIX;
        ExamPaperDO newPaper = new ExamPaperDO().setCategoryId(paper.getCategoryId()).setName(name)
                .setMode(paper.getMode()).setTotalScore(paper.getTotalScore())
                .setObjectiveScore(paper.getObjectiveScore()).setQuestionCount(paper.getQuestionCount())
                .setSuggestMinutes(paper.getSuggestMinutes()).setSections(paper.getSections())
                .setStatus(ExamPaperStatusEnum.DRAFT.getStatus()).setRemark(paper.getRemark());
        paperMapper.insert(newPaper);

        // 3. 复制规则与固定试题；不复制快照，新的草稿使用题库中最新的内容
        if (CollUtil.isNotEmpty(rules)) {
            List<ExamPaperRuleDO> createRules = convertList(rules, rule -> new ExamPaperRuleDO()
                    .setPaperId(newPaper.getId()).setSectionKey(rule.getSectionKey()).setBankId(rule.getBankId())
                    .setKnowledgeId(rule.getKnowledgeId()).setQuestionType(rule.getQuestionType())
                    .setDifficulty(rule.getDifficulty()).setQuestionCount(rule.getQuestionCount())
                    .setScore(rule.getScore()).setSort(rule.getSort()));
            paperRuleMapper.insertBatch(createRules);
        }
        if (CollUtil.isNotEmpty(questions)) {
            List<ExamPaperQuestionDO> createQuestions = convertList(questions, question -> new ExamPaperQuestionDO()
                    .setPaperId(newPaper.getId()).setSectionKey(question.getSectionKey()).setRuleId(RULE_ID_FIXED)
                    .setQuestionId(question.getQuestionId()).setQuestionType(question.getQuestionType())
                    .setScore(question.getScore()).setScoreRule(question.getScoreRule()).setSort(question.getSort()));
            paperQuestionMapper.insertBatch(createQuestions);
        }
        return newPaper.getId();
    }

    // ========== 预览与抽题 ==========

    @Override
    public ExamPaperPreviewRespVO getPaperPreview(Long id) {
        // 1. 校验存在，并随机抽题
        ExamPaperDO paper = validatePaperExists(id);
        List<ExamPaperQuestionDO> paperQuestions = drawPaperQuestionList(paper, RandomUtil.randomLong());
        Map<String, List<ExamPaperQuestionDO>> questionMap = convertMultiMap(
                paperQuestions, ExamPaperQuestionDO::getSectionKey);

        // 2. 按大题顺序拼接
        List<ExamPaperPreviewRespVO.Section> sections = new ArrayList<>();
        int sort = 0;
        List<ExamPaperDO.Section> paperSections = CollUtil.emptyIfNull(paper.getSections());
        for (ExamPaperDO.Section section : paperSections) {
            List<ExamPaperPreviewRespVO.Question> questions = new ArrayList<>();
            List<ExamPaperQuestionDO> sectionQuestions = questionMap.getOrDefault(section.getKey(), Collections.emptyList());
            for (ExamPaperQuestionDO item : sectionQuestions) {
                questions.add(buildPreviewQuestion(item, ++sort));
            }
            sections.add(new ExamPaperPreviewRespVO.Section().setTitle(section.getTitle()).setQuestions(questions));
        }
        return new ExamPaperPreviewRespVO().setId(id).setName(paper.getName()).setStatus(paper.getStatus())
                .setRemark(paper.getRemark()).setTotalScore(paper.getTotalScore())
                .setSuggestMinutes(paper.getSuggestMinutes()).setSections(sections);
    }

    /**
     * 构建预览的试题：包含答案、判分规则与解析，打印空白卷时由前端隐藏
     *
     * @param item 试卷试题，需要包含快照
     * @param sort 题号
     * @return 预览的试题
     */
    private ExamPaperPreviewRespVO.Question buildPreviewQuestion(ExamPaperQuestionDO item, int sort) {
        ExamQuestionDO.Snapshot snapshot = item.getSnapshot();
        return new ExamPaperPreviewRespVO.Question()
                .setQuestionId(item.getQuestionId()).setSort(sort).setType(snapshot.getType())
                .setScore(item.getScore()).setStem(snapshot.getStem()).setMediaConfig(snapshot.getMediaConfig())
                .setOptions(snapshot.getOptions()).setAllowAttachment(snapshot.getAllowAttachment())
                .setStandardAnswer(snapshot.getStandardAnswer()).setScoreRule(snapshot.getScoreRule())
                .setAnalysis(snapshot.getAnalysis());
    }

    @Override
    public List<ExamPaperQuestionDO> drawPaperQuestionList(ExamPaperDO paper, long seed) {
        // 1.1 固定试题：已发布使用冻结的快照；草稿使用题库中最新的内容，忽略已停用或已删除的试题
        List<ExamPaperQuestionDO> fixedQuestions = paperQuestionMapper.selectListByPaperIdAndRuleId(
                paper.getId(), RULE_ID_FIXED);
        Set<Long> fixedIds = convertSet(fixedQuestions, ExamPaperQuestionDO::getQuestionId);
        if (ObjUtil.equal(paper.getStatus(), ExamPaperStatusEnum.DRAFT.getStatus())) {
            Map<Long, ExamQuestionDO> questionMap = questionService.getQuestionMap(fixedIds);
            fixedQuestions = filterList(fixedQuestions,
                    question -> isQuestionValid(questionMap.get(question.getQuestionId())));
            fixedQuestions.forEach(question -> question.setSnapshot(
                    buildSnapshot(questionMap.get(question.getQuestionId()), question.getScoreRule())));
        }
        List<ExamPaperQuestionDO> questions = new ArrayList<>(fixedQuestions);
        // 1.2 随机试题：按种子从题库中当前启用的试题抽取
        List<ExamPaperRuleDO> rules = paperRuleMapper.selectListByPaperId(paper.getId());
        if (CollUtil.isNotEmpty(rules)) {
            questions.addAll(drawRuleQuestionList(paper.getId(), rules, fixedIds, seed));
        }

        // 2. 按大题顺序排列；大题内的顺序，由抽题结果决定
        Map<String, List<ExamPaperQuestionDO>> questionMap = convertMultiMap(
                questions, ExamPaperQuestionDO::getSectionKey);
        List<ExamPaperQuestionDO> result = new ArrayList<>();
        List<ExamPaperDO.Section> sections = CollUtil.emptyIfNull(paper.getSections());
        for (ExamPaperDO.Section section : sections) {
            result.addAll(questionMap.getOrDefault(section.getKey(), Collections.emptyList()));
        }
        return result;
    }

    /**
     * 按种子从每条规则的题池中抽题，并构建试题快照；开考时写入答卷后冻结
     *
     * @param paperId 试卷编号
     * @param rules 抽题规则列表
     * @param fixedIds 固定试题编号，不参与抽题
     * @param seed 随机种子
     * @return 抽中的试卷试题列表，包含快照
     */
    private List<ExamPaperQuestionDO> drawRuleQuestionList(Long paperId, List<ExamPaperRuleDO> rules,
                                                           Set<Long> fixedIds, long seed) {
        // 1. 抽题；题量不足时抛出异常
        List<Set<Long>> pools = getRulePools(rules, fixedIds);
        List<List<Long>> drawIds = ExamPaperUtils.draw(pools,
                convertList(rules, ExamPaperRuleDO::getQuestionCount), fixedIds, seed);
        if (drawIds == null) {
            throw exception(PAPER_RULE_NOT_ENOUGH, "请调整抽题规则或补充试题");
        }

        // 2. 构建试卷试题
        Map<Long, ExamQuestionDO> questionMap = questionService.getQuestionMap(
                convertSetByFlatMap(drawIds, List::stream));
        List<ExamPaperQuestionDO> result = new ArrayList<>();
        for (int i = 0; i < rules.size(); i++) {
            ExamPaperRuleDO rule = rules.get(i);
            for (Long questionId : drawIds.get(i)) {
                ExamQuestionDO question = questionMap.get(questionId);
                if (question == null) {
                    continue;
                }
                result.add(new ExamPaperQuestionDO().setPaperId(paperId).setSectionKey(rule.getSectionKey())
                        .setRuleId(rule.getId()).setQuestionId(questionId).setQuestionType(question.getType())
                        .setScore(rule.getScore()).setSnapshot(buildSnapshot(question, null)));
            }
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
    public List<ExamPaperDO> getPaperListByStatuses(Collection<Integer> statuses) {
        return paperMapper.selectListByStatuses(statuses);
    }

    @Override
    public List<ExamPaperDO> getPaperList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return paperMapper.selectByIds(ids);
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
        return paperQuestionMapper.selectPaperCountByQuestionId(questionId);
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

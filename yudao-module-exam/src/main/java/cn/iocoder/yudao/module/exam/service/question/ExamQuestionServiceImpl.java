package cn.iocoder.yudao.module.exam.service.question;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionImportErrorExcelVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionImportExcelVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionImportItemRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionImportRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionStatRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionTextImportReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionUpdateBankReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.question.ExamQuestionMapper;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.category.ExamCategoryTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionService;
import cn.iocoder.yudao.module.exam.util.ExamHtmlUtils;
import cn.iocoder.yudao.module.exam.util.ExamQuestionUtils;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.count;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;

/**
 * 考试试题 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class ExamQuestionServiceImpl implements ExamQuestionService {

    /**
     * 批量插入时，每批的数量
     */
    private static final int INSERT_BATCH_SIZE = 200;
    /**
     * 文本导入的试题数量上限
     */
    private static final int TEXT_MAX_COUNT = 200;
    /**
     * 文本导入的大小上限，单位：KB
     */
    private static final int TEXT_MAX_KB = 200;
    /**
     * Excel 导入的上限
     */
    private static final int EXCEL_MAX_COUNT = 1000;

    @Resource
    private ExamQuestionMapper questionMapper;

    @Resource
    private ExamBankService bankService;
    @Resource
    private ExamCategoryService categoryService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamPaperService paperService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamAnswerService answerService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamUserQuestionService userQuestionService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createQuestion(ExamQuestionSaveReqVO createReqVO) {
        // 1.1 校验题库存在且启用
        bankService.validateBank(createReqVO.getBankId());
        // 1.2 校验试题内容
        validateQuestionContent(createReqVO);
        categoryService.validateCategory(createReqVO.getKnowledgeId(), ExamCategoryTypeEnum.KNOWLEDGE.getType());

        // 2. 插入
        ExamQuestionDO question = buildQuestion(createReqVO);
        questionMapper.insert(question);
        return question.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateQuestion(ExamQuestionSaveReqVO updateReqVO) {
        // 1.1 校验存在
        ExamQuestionDO question = validateQuestionExists(updateReqVO.getId());
        // 1.2 校验题库、知识点存在且启用
        bankService.validateBank(updateReqVO.getBankId());
        categoryService.validateCategory(updateReqVO.getKnowledgeId(), ExamCategoryTypeEnum.KNOWLEDGE.getType());
        // 1.3 校验试题内容；题型不允许修改，沿用原题型
        updateReqVO.setType(question.getType());
        validateQuestionContent(updateReqVO);

        // 2. 更新；选项为空时也写入空数组，避免残留旧选项
        ExamQuestionDO updateObj = buildQuestion(updateReqVO);
        if (updateObj.getOptions() == null) {
            updateObj.setOptions(Collections.emptyList());
        }
        questionMapper.updateById(updateObj);

        // TODO DONE @AI：这种是不是也要写注释噢。agents md  里面加下；已补充“3.”步骤注释；规则见 backend.md BE-SVC-018，已补充“校验 + 主体调用也算两步”的说明
        // 3. 题库变更时，同步用户刷题记录的题库
        if (ObjUtil.notEqual(question.getBankId(), updateReqVO.getBankId())) {
            userQuestionService.updateQuestionBankAndType(
                    question.getId(), updateReqVO.getBankId(), updateReqVO.getType());
        }
    }

    /**
     * 规范化并校验试题内容，不通过时抛出异常
     *
     * @param reqVO 试题
     */
    @VisibleForTesting
    void validateQuestionContent(ExamQuestionSaveReqVO reqVO) {
        ExamQuestionUtils.normalize(reqVO);
        List<String> errors = ExamQuestionUtils.validate(reqVO);
        if (CollUtil.isNotEmpty(errors)) {
            throw exception(QUESTION_INVALID, String.join("；", errors));
        }
    }

    /**
     * 构建试题 DO
     *
     * @param reqVO 试题
     * @return 试题 DO
     */
    private ExamQuestionDO buildQuestion(ExamQuestionSaveReqVO reqVO) {
        ExamQuestionDO question = BeanUtils.toBean(reqVO, ExamQuestionDO.class);
        // 复杂对象直接引用，避免属性复制时丢失泛型
        return question.setOptions(reqVO.getOptions()).setStandardAnswer(reqVO.getStandardAnswer())
                .setScoreRule(reqVO.getScoreRule());
    }

    @Override
    public void updateQuestionStatusList(Collection<Long> ids, Integer status) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        questionMapper.updateByIds(ids, new ExamQuestionDO().setStatus(status));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateQuestionBankList(ExamQuestionUpdateBankReqVO updateReqVO) {
        // 校验目标题库存在且启用
        bankService.validateBank(updateReqVO.getBankId());

        // 更新
        questionMapper.updateByIds(updateReqVO.getIds(), new ExamQuestionDO().setBankId(updateReqVO.getBankId()));
        userQuestionService.updateQuestionBankList(updateReqVO.getIds(), updateReqVO.getBankId());
    }

    @Override
    public void deleteQuestion(Long id) {
        // 1.1 校验存在
        validateQuestionExists(id);
        // 1.2 校验没有被试卷使用
        Long paperCount = paperService.getPaperCountByQuestionId(id);
        if (paperCount > 0) {
            throw exception(QUESTION_USED_BY_PAPER, paperCount);
        }

        // 2. 删除
        questionMapper.deleteById(id);
    }

    /**
     * 校验试题存在
     *
     * @param id 编号
     * @return 试题
     */
    @VisibleForTesting
    ExamQuestionDO validateQuestionExists(Long id) {
        ExamQuestionDO question = questionMapper.selectById(id);
        if (question == null) {
            throw exception(QUESTION_NOT_EXISTS);
        }
        return question;
    }

    @Override
    public ExamQuestionDO getQuestion(Long id) {
        return questionMapper.selectById(id);
    }

    @Override
    public PageResult<ExamQuestionDO> getQuestionPage(ExamQuestionPageReqVO pageReqVO) {
        return questionMapper.selectPage(pageReqVO, getKnowledgeIds(pageReqVO.getKnowledgeId()));
    }

    /**
     * 获得知识点及其全部下级的编号
     *
     * @param knowledgeId 知识点编号
     * @return 知识点编号集合；为空或“无知识点”时返回 null，表示不过滤
     */
    private Set<Long> getKnowledgeIds(Long knowledgeId) {
        if (knowledgeId == null || ObjUtil.equal(knowledgeId, ExamQuestionDO.KNOWLEDGE_ID_NONE)) {
            return null;
        }
        return categoryService.getCategoryIdsWithChildren(knowledgeId);
    }

    @Override
    public List<ExamQuestionDO> getQuestionList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return questionMapper.selectByIds(ids);
    }

    @Override
    public Map<Long, ExamQuestionDO> getQuestionSimpleMap(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        return convertMap(questionMapper.selectSimpleListByIds(ids), ExamQuestionDO::getId);
    }

    @Override
    public List<Long> getEnableQuestionIdListByBankId(Long bankId) {
        return convertList(questionMapper.selectIdListByBankIdAndStatus(bankId, CommonStatusEnum.ENABLE.getStatus()),
                ExamQuestionDO::getId);
    }

    @Override
    public List<Long> getEnableQuestionIdListByRule(Long bankId, Integer type, Long knowledgeId, Integer difficulty) {
        Integer queryDifficulty = ObjUtil.equal(difficulty, 0) ? null : difficulty;
        return convertList(questionMapper.selectIdListByRule(bankId, type, getKnowledgeIds(knowledgeId),
                queryDifficulty), ExamQuestionDO::getId);
    }

    @Override
    public ExamQuestionStatRespVO getQuestionStat(Long id) {
        Map<Integer, Long> resultCountMap = answerService.getAnswerQuestionResultCountMapByQuestionId(id);
        Long rightCount = resultCountMap.getOrDefault(ExamAnswerResultEnum.RIGHT.getResult(), 0L);
        Long partialCount = resultCountMap.getOrDefault(ExamAnswerResultEnum.PARTIAL.getResult(), 0L);
        Long wrongCount = resultCountMap.getOrDefault(ExamAnswerResultEnum.WRONG.getResult(), 0L);
        return new ExamQuestionStatRespVO().setPaperCount(paperService.getPaperCountByQuestionId(id))
                .setAnswerCount(rightCount + partialCount + wrongCount)
                .setRightCount(rightCount).setPartialCount(partialCount)
                .setWrongUserCount(userQuestionService.getWrongUserCountByQuestionId(id));
    }

    @Override
    public Long getQuestionCountByBankId(Long bankId) {
        return questionMapper.selectCountByBankId(bankId);
    }

    @Override
    public Map<Long, Long> getQuestionCountMapByKnowledgeIds(Collection<Long> knowledgeIds) {
        if (CollUtil.isEmpty(knowledgeIds)) {
            return Collections.emptyMap();
        }
        return questionMapper.selectCountMapGroupByKnowledgeId(knowledgeIds);
    }

    @Override
    public Map<Long, Long> getEnableQuestionCountMapByBankIds(Collection<Long> bankIds) {
        if (CollUtil.isEmpty(bankIds)) {
            return Collections.emptyMap();
        }
        return questionMapper.selectCountMapGroupByBankId(bankIds, CommonStatusEnum.ENABLE.getStatus());
    }

    @Override
    public Map<Integer, Long> getEnableQuestionCountMapByBankId(Long bankId) {
        return questionMapper.selectCountMapGroupByType(bankId, CommonStatusEnum.ENABLE.getStatus());
    }

    // ========== 文本导入 ==========

    @Override
    public ExamQuestionImportRespVO parseQuestionText(ExamQuestionTextImportReqVO reqVO) {
        // 1. 校验题库存在且启用
        if (reqVO.getBankId() != null) {
            bankService.validateBank(reqVO.getBankId());
        }

        // TODO DONE @AI：方法注释；agents md 里加下。一般来说，只要前面是校验，后面识别的，最好有个方法内注释，更有层次感；已按“1. 校验 / 2. 解析”补充方法内序号注释；规则见 backend.md BE-SVC-018，已补充“校验 + 主体调用也算两步”的说明
        // 2. 解析并预检
        return buildImportResult(parseTextItems(reqVO), 0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ExamQuestionImportRespVO importQuestionText(ExamQuestionTextImportReqVO reqVO) {
        // 1. 校验题库存在且启用
        bankService.validateBank(reqVO.getBankId());

        // TODO DONE @AI：方法注释；agents md 里加下。一般来说，只要前面是校验，后面识别的，最好有个方法内注释，更有层次感；已按“1. 校验 / 2. 解析并导入”补充方法内序号注释；规则见 backend.md BE-SVC-018，已补充“校验 + 主体调用也算两步”的说明
        // 2. 解析并导入预检通过的试题
        return importItems(parseTextItems(reqVO), reqVO.getSkipDuplicate());
    }

    /**
     * 解析文本中的试题，并预检
     *
     * @param reqVO 导入信息
     * @return 预检后的试题列表
     */
    private List<ExamQuestionImportItemRespVO> parseTextItems(ExamQuestionTextImportReqVO reqVO) {
        // 1. 校验上限
        if (reqVO.getText().getBytes(StandardCharsets.UTF_8).length > TEXT_MAX_KB * 1024) {
            throw exception(QUESTION_IMPORT_TEXT_EXCEED, TEXT_MAX_KB);
        }
        // 2. 解析
        List<ExamQuestionImportItemRespVO> items = ExamQuestionUtils.parseText(reqVO.getText());
        if (items.size() > TEXT_MAX_COUNT) {
            throw exception(QUESTION_IMPORT_EXCEED, TEXT_MAX_COUNT);
        }
        // 3. 校验
        validateItems(reqVO.getBankId(), items);
        return items;
    }

    // ========== Excel 导入 ==========

    @Override
    public ExamQuestionImportRespVO parseQuestionExcel(Long bankId, MultipartFile file) {
        // 1. 校验题库存在且启用
        if (bankId != null) {
            bankService.validateBank(bankId);
        }

        // TODO DONE @AI：方法注释；agents md 里加下。一般来说，只要前面是校验，后面识别的，最好有个方法内注释，更有层次感；已按“1. 校验 / 2. 解析”补充方法内序号注释；规则见 backend.md BE-SVC-018，已补充“校验 + 主体调用也算两步”的说明
        // 2. 读取 Excel 并预检
        return buildImportResult(parseExcelItems(bankId, readExcel(file)), 0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ExamQuestionImportRespVO importQuestionExcel(Long bankId, MultipartFile file, Boolean skipDuplicate) {
        // 1. 校验题库存在且启用
        bankService.validateBank(bankId);

        // TODO DONE @AI：方法注释；agents md 里加下。一般来说，只要前面是校验，后面识别的，最好有个方法内注释，更有层次感；已按“1. 校验 / 2. 解析并导入”补充方法内序号注释；规则见 backend.md BE-SVC-018，已补充“校验 + 主体调用也算两步”的说明
        // 2. 读取 Excel，并导入预检通过的试题
        return importItems(parseExcelItems(bankId, readExcel(file)), skipDuplicate);
    }

    @Override
    public List<ExamQuestionImportErrorExcelVO> getImportErrorList(Long bankId, MultipartFile file) {
        // 1. 读取 Excel 并预检
        List<ExamQuestionImportExcelVO> rows = readExcel(file);
        List<ExamQuestionImportItemRespVO> items = parseExcelItems(bankId, rows);

        // 2. 收集未通过的行
        List<ExamQuestionImportErrorExcelVO> result = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            if (CollUtil.isEmpty(items.get(i).getErrors())) {
                continue;
            }
            ExamQuestionImportErrorExcelVO row = BeanUtils.toBean(rows.get(i), ExamQuestionImportErrorExcelVO.class);
            row.setErrorMessage(String.join("；", items.get(i).getErrors()));
            result.add(row);
        }
        return result;
    }

    /**
     * 读取 Excel 中的试题行，并校验不为空、不超过上限
     *
     * @param file Excel 文件
     * @return 试题行列表
     */
    private List<ExamQuestionImportExcelVO> readExcel(MultipartFile file) {
        List<ExamQuestionImportExcelVO> rows;
        try {
            // 多读 1 行，用于判断是否超过上限
            rows = ExcelUtils.read(file, ExamQuestionImportExcelVO.class, EXCEL_MAX_COUNT + 1);
        } catch (Exception ex) {
            log.warn("[readExcel][文件({}) 解析失败]", file.getOriginalFilename(), ex);
            throw exception(QUESTION_IMPORT_FILE_INVALID);
        }
        if (CollUtil.isEmpty(rows)) {
            throw exception(QUESTION_IMPORT_EMPTY);
        }
        if (rows.size() > EXCEL_MAX_COUNT) {
            throw exception(QUESTION_IMPORT_EXCEED, EXCEL_MAX_COUNT);
        }
        return rows;
    }

    // TODO DONE @AI：犯法注释；一般 service 的 private 方法，都写下注释；agents md 记下；已补充方法 Javadoc；规则已有 backend.md BE-JAVA-008
    /**
     * 解析 Excel 中的试题行，并预检
     *
     * @param bankId 题库编号
     * @param rows 试题行列表
     * @return 预检后的试题列表
     */
    private List<ExamQuestionImportItemRespVO> parseExcelItems(Long bankId, List<ExamQuestionImportExcelVO> rows) {
        List<ExamQuestionImportItemRespVO> items = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            // 第 1 行是表头，因此数据从第 2 行开始
            items.add(parseExcelRow(rows.get(i)).setStartLine(i + 2).setEndLine(i + 2));
        }
        validateItems(bankId, items);
        return items;
    }

    // TODO DONE @AI：犯法注释；一般 service 的 private 方法，都写下注释；agents md 记下；已补充方法 Javadoc；规则已有 backend.md BE-JAVA-008
    /**
     * 解析 Excel 中的一行试题；无法识别的值追加到错误列表，不抛出异常
     *
     * @param row 试题行
     * @return 试题
     */
    @VisibleForTesting
    ExamQuestionImportItemRespVO parseExcelRow(ExamQuestionImportExcelVO row) {
        ExamQuestionImportItemRespVO item = new ExamQuestionImportItemRespVO();
        List<String> errors = item.getErrors();
        // 1. 题型、难度、分值
        Integer type = ExamQuestionUtils.parseType(row.getType());
        if (type == null && StrUtil.isNotBlank(row.getType())) {
            errors.add(StrUtil.format("无法识别题型“{}”", row.getType()));
        }
        ExamQuestionSaveReqVO question = new ExamQuestionSaveReqVO().setType(type)
                .setStem(ExamHtmlUtils.fromText(row.getStem())).setAnalysis(ExamHtmlUtils.fromText(row.getAnalysis()))
                .setAllowAttachment(ExamQuestionUtils.parseAllowAttachment(row.getAllowAttachment(), errors));
        if (StrUtil.isNotBlank(row.getDifficulty())) {
            question.setDifficulty(ExamQuestionUtils.parseDifficulty(row.getDifficulty()));
            if (question.getDifficulty() == null) {
                errors.add(StrUtil.format("无法识别难度“{}”", row.getDifficulty()));
            }
        }
        if (StrUtil.isNotBlank(row.getDefaultScore())) {
            question.setDefaultScore(ExamQuestionUtils.parseScore(row.getDefaultScore()));
            if (question.getDefaultScore() == null) {
                errors.add(StrUtil.format("无法识别分值“{}”", row.getDefaultScore()));
            }
        }
        // 2. 选项：按纯文本保留；保留中间的空选项，由内容校验提示
        List<String> contents = CollUtil.newArrayList(row.getOptionA(), row.getOptionB(), row.getOptionC(),
                row.getOptionD(), row.getOptionE(), row.getOptionF());
        while (CollUtil.isNotEmpty(contents) && StrUtil.isBlank(CollUtil.getLast(contents))) {
            contents.remove(contents.size() - 1);
        }
        List<ExamQuestionDO.Option> options = new ArrayList<>();
        for (int i = 0; i < contents.size(); i++) {
            options.add(new ExamQuestionDO.Option(String.valueOf((char) ('A' + i)),
                    StrUtil.trimToEmpty(contents.get(i))));
        }
        question.setOptions(options);
        // 3. 答案、判分规则
        question.setStandardAnswer(ExamQuestionUtils.parseAnswer(type, StrUtil.trim(row.getAnswer()), errors));
        errors.addAll(ExamQuestionUtils.parseScoreRule(row.getScoreRule(), question));
        return item.setQuestion(question).setKnowledgeName(StrUtil.trim(row.getKnowledgeName()));
    }

    // TODO DONE @AI：犯法注释；一般 service 的 private 方法，都写下注释；agents md 记下；原 parseAllowAttachment 已迁入 ExamQuestionUtils，并补充 Javadoc；规则已有 backend.md BE-JAVA-008
    // TODO DONE @AI：这里的是、否之类的，是不是得有枚举啊，应该 validator 或者 parser 里面搞下？；已迁入 ExamQuestionUtils#parseAllowAttachment，“是/否”写法收敛为 ALLOW_ATTACHMENT_TRUE_WORDS / ALLOW_ATTACHMENT_FALSE_WORDS 常量
    // TODO DONE @AI：多个值，是不是要 strutil equalsany 噢。是不是 agents md 漏出来了；已改为 StrUtil.equalsAnyIgnoreCase；规则已有 backend.md BE-EQ-012

    @Override
    public List<ExamQuestionImportExcelVO> getImportTemplateList() {
        return Arrays.asList(
                new ExamQuestionImportExcelVO().setType("单选题").setDifficulty("简单").setDefaultScore("2")
                        .setStem("火警电话是？").setOptionA("110").setOptionB("119").setOptionC("120").setOptionD("122")
                        .setAnswer("B").setAnalysis("火警电话为 119。"),
                new ExamQuestionImportExcelVO().setType("多选题").setDifficulty("中等").setDefaultScore("4")
                        .setStem("以下哪些属于个人防护用品？").setOptionA("安全帽").setOptionB("防护手套")
                        .setOptionC("办公桌").setOptionD("护目镜").setAnswer("ABD").setScoreRule("漏选得半分"),
                new ExamQuestionImportExcelVO().setType("判断题").setDifficulty("简单").setDefaultScore("1")
                        .setStem("电气火灾可以直接用水扑救。").setAnswer("错").setAnalysis("应先切断电源。"),
                new ExamQuestionImportExcelVO().setType("填空题").setDifficulty("中等").setDefaultScore("2")
                        .setStem("安全生产方针是安全第一、___、___。").setAnswer("预防为主|预防;综合治理")
                        .setScoreRule("无序"),
                new ExamQuestionImportExcelVO().setType("简答题").setDifficulty("困难").setDefaultScore("10")
                        .setStem("简述触电事故的现场处置步骤。").setAnswer("先断电，再施救，并拨打 120。")
                        .setScoreRule("关键词:断电,施救,120").setAllowAttachment("否"));
    }

    // ========== 预检与入库 ==========

    /**
     * 校验试题内容、匹配知识点，并标记疑似重复的试题
     *
     * @param bankId 题库编号
     * @param items 试题列表
     */
    @VisibleForTesting
    void validateItems(Long bankId, List<ExamQuestionImportItemRespVO> items) {
        // 1. 准备数据：启用的知识点、题库已有的题干
        Map<String, List<Long>> knowledgeMap = convertMultiMap(
                categoryService.getEnableCategoryList(ExamCategoryTypeEnum.KNOWLEDGE.getType()),
                ExamCategoryDO::getName, ExamCategoryDO::getId);
        Set<String> stems = convertSet(questionMapper.selectStemListByBankId(bankId),
                question -> ExamHtmlUtils.toCompareText(question.getStem()));
        Map<String, Integer> itemStems = new HashMap<>();

        // 2. 逐个校验
        for (ExamQuestionImportItemRespVO item : items) {
            ExamQuestionSaveReqVO question = item.getQuestion().setBankId(bankId);
            // 2.1 匹配知识点
            if (StrUtil.isNotEmpty(item.getKnowledgeName())) {
                List<Long> knowledgeIds = knowledgeMap.get(item.getKnowledgeName());
                if (CollUtil.isEmpty(knowledgeIds)) {
                    item.getErrors().add(StrUtil.format("知识点“{}”不存在或已停用", item.getKnowledgeName()));
                } else if (knowledgeIds.size() > 1) {
                    item.getErrors().add(StrUtil.format("知识点“{}”存在重名，请手动关联", item.getKnowledgeName()));
                } else {
                    question.setKnowledgeId(knowledgeIds.get(0));
                }
            }
            // 2.2 校验内容；去重是因为解析与校验可能给出相同的错误
            ExamQuestionUtils.normalize(question);
            item.getErrors().addAll(ExamQuestionUtils.validate(question));
            item.setErrors(CollUtil.distinct(item.getErrors()));
            // 2.3 标记疑似重复：仅对无校验错误的项写入批次查重集，避免报错题污染后续合法题
            String stem = ExamHtmlUtils.toCompareText(question.getStem());
            if (StrUtil.isNotEmpty(stem)) {
                boolean valid = CollUtil.isEmpty(item.getErrors());
                boolean inBatch = valid ? itemStems.putIfAbsent(stem, item.getStartLine()) != null
                        : itemStems.containsKey(stem);
                item.setDuplicate(stems.contains(stem) || inBatch);
            }
        }
    }

    /**
     * 导入预检通过的试题
     *
     * @param items 预检后的试题列表
     * @param skipDuplicate 是否跳过疑似重复的试题
     * @return 导入结果
     */
    private ExamQuestionImportRespVO importItems(List<ExamQuestionImportItemRespVO> items, Boolean skipDuplicate) {
        // 1. 过滤出可导入的试题
        List<ExamQuestionImportItemRespVO> importItems = filterList(items, item -> CollUtil.isEmpty(item.getErrors())
                && !(Boolean.TRUE.equals(skipDuplicate) && Boolean.TRUE.equals(item.getDuplicate())));

        // 2. 批量插入
        if (CollUtil.isNotEmpty(importItems)) {
            questionMapper.insertBatch(convertList(importItems, item -> buildQuestion(item.getQuestion())),
                    INSERT_BATCH_SIZE);
        }
        return buildImportResult(items, importItems.size());
    }

    /**
     * 构建导入结果，统计通过、错误、疑似重复与导入的数量
     *
     * @param items 预检后的试题列表
     * @param importCount 导入的数量
     * @return 导入结果
     */
    private ExamQuestionImportRespVO buildImportResult(List<ExamQuestionImportItemRespVO> items, int importCount) {
        int errorCount = (int) count(items, item -> CollUtil.isNotEmpty(item.getErrors()));
        return new ExamQuestionImportRespVO().setItems(items)
                .setValidCount(items.size() - errorCount).setErrorCount(errorCount)
                .setDuplicateCount((int) count(items, item -> CollUtil.isEmpty(item.getErrors())
                        && Boolean.TRUE.equals(item.getDuplicate())))
                .setImportCount(importCount);
    }

}

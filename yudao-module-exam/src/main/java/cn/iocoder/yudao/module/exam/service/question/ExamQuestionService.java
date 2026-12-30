package cn.iocoder.yudao.module.exam.service.question;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionAiAnalysisReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionAiGenerateReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionImportExcelVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionImportRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionTextImportReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionUpdateBankReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import jakarta.validation.Valid;
import reactor.core.publisher.Flux;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 考试试题 Service 接口
 *
 * @author 芋道源码
 */
public interface ExamQuestionService {

    /**
     * 新增试题
     *
     * @param createReqVO 新增信息
     * @return 编号
     */
    Long createQuestion(@Valid ExamQuestionSaveReqVO createReqVO);

    /**
     * 更新试题；已发布的试卷与历史答卷使用快照，不受影响
     *
     * @param updateReqVO 更新信息
     */
    void updateQuestion(@Valid ExamQuestionSaveReqVO updateReqVO);

    /**
     * 批量更新试题状态
     *
     * @param ids 编号数组
     * @param status 状态
     */
    void updateQuestionStatusList(Collection<Long> ids, Integer status);

    /**
     * 批量移动试题到其它题库
     *
     * @param updateReqVO 更新信息
     */
    void updateQuestionBankList(@Valid ExamQuestionUpdateBankReqVO updateReqVO);

    /**
     * 删除试题
     *
     * @param id 编号
     */
    void deleteQuestion(Long id);

    /**
     * 查询试题
     *
     * @param id 编号
     * @return 试题
     */
    ExamQuestionDO getQuestion(Long id);

    /**
     * 查询试题分页
     *
     * @param pageReqVO 分页查询
     * @return 试题分页
     */
    PageResult<ExamQuestionDO> getQuestionPage(ExamQuestionPageReqVO pageReqVO);

    /**
     * 查询试题列表
     *
     * @param ids 编号数组
     * @return 试题列表
     */
    List<ExamQuestionDO> getQuestionList(Collection<Long> ids);

    /**
     * 查询试题 Map
     *
     * @param ids 编号数组
     * @return 试题 Map
     */
    default Map<Long, ExamQuestionDO> getQuestionMap(Collection<Long> ids) {
        return convertMap(getQuestionList(ids), ExamQuestionDO::getId);
    }

    /**
     * 查询试题精简 Map（仅包含编号、题库编号、题型与状态）
     *
     * @param ids 编号数组
     * @return 试题精简 Map
     */
    Map<Long, ExamQuestionDO> getQuestionSimpleMap(Collection<Long> ids);

    /**
     * 查询题库下启用的试题编号，按编号升序
     *
     * @param bankId 题库编号
     * @return 试题编号列表
     */
    List<Long> getEnableQuestionIdListByBankId(Long bankId);

    /**
     * 查询抽题规则可以抽取的试题编号，按编号升序
     *
     * @param bankId 题库编号
     * @param type 题型
     * @param knowledgeId 知识点编号，包含它的全部下级；为空或 0 表示不限
     * @param difficulty 难度；为空或 0 表示不限
     * @return 试题编号列表
     */
    List<Long> getEnableQuestionIdListByRule(Long bankId, Integer type, Long knowledgeId, Integer difficulty);

    /**
     * 查询题库下的试题数量，包含已停用的试题
     *
     * @param bankId 题库编号
     * @return 数量
     */
    Long getQuestionCountByBankId(Long bankId);

    /**
     * 查询知识点下的试题数量
     *
     * @param knowledgeIds 知识点编号数组
     * @return 知识点编号与试题数量的映射
     */
    Map<Long, Long> getQuestionCountMapByKnowledgeIds(Collection<Long> knowledgeIds);

    /**
     * 查询题库下的启用试题数量
     *
     * @param bankIds 题库编号数组
     * @return 题库编号与试题数量的映射
     */
    Map<Long, Long> getEnableQuestionCountMapByBankIds(Collection<Long> bankIds);

    /**
     * 查询题库下各题型的启用试题数量
     *
     * @param bankIds 题库编号数组
     * @return 题库编号与「题型与试题数量的映射」的映射
     */
    Map<Long, Map<Integer, Long>> getEnableQuestionTypeCountMapByBankIds(Collection<Long> bankIds);

    // ========== 导入 ==========

    /**
     * 预检文本中的试题，不写入数据
     *
     * @param reqVO 导入信息
     * @return 预检结果
     */
    ExamQuestionImportRespVO parseQuestionText(@Valid ExamQuestionTextImportReqVO reqVO);

    /**
     * 导入文本中预检通过的试题
     *
     * @param reqVO 导入信息
     * @return 导入结果
     */
    ExamQuestionImportRespVO importQuestionText(@Valid ExamQuestionTextImportReqVO reqVO);

    /**
     * 预检 Excel 中的试题，不写入数据
     *
     * @param bankId 题库编号
     * @param rows Excel 中的试题行
     * @return 预检结果
     */
    ExamQuestionImportRespVO parseQuestionExcel(Long bankId, List<ExamQuestionImportExcelVO> rows);

    /**
     * 导入 Excel 中预检通过的试题
     *
     * @param bankId 题库编号
     * @param rows Excel 中的试题行
     * @param skipDuplicate 是否跳过疑似重复的试题
     * @return 导入结果
     */
    ExamQuestionImportRespVO importQuestionExcel(Long bankId, List<ExamQuestionImportExcelVO> rows,
                                                 Boolean skipDuplicate);

    /**
     * 查询导入模板的示例数据，每种题型 1 行
     *
     * @return 示例数据
     */
    List<ExamQuestionImportExcelVO> getImportTemplateList();

    // ========== AI 生成 ==========

    /**
     * 查询 AI 生成是否可用
     *
     * @return 是否可用；没有配置 ChatModel 时返回 false
     */
    Boolean isAiEnabled();

    /**
     * AI 出题（流式），内容为极速录题的文本格式
     *
     * @param reqVO 出题要求
     * @return 增量文本；没有配置模型、生成失败时，返回错误事件，不抛出异常
     */
    Flux<CommonResult<String>> streamAiGenerateQuestions(@Valid ExamQuestionAiGenerateReqVO reqVO);

    /**
     * AI 生成答案解析（流式），内容为纯文本
     *
     * @param reqVO 试题信息
     * @return 增量文本；没有配置模型、生成失败时，返回错误事件，不抛出异常
     */
    Flux<CommonResult<String>> streamAiGenerateAnalysis(@Valid ExamQuestionAiAnalysisReqVO reqVO);

}

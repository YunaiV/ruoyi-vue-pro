package cn.iocoder.yudao.module.exam.service.paper;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperCopyRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperPreviewRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperRuleStockReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperRuleStockRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 考试试卷 Service 接口
 *
 * @author 芋道源码
 */
public interface ExamPaperService {

    /**
     * 新增试卷草稿
     *
     * @param createReqVO 新增信息
     * @return 编号
     */
    Long createPaper(@Valid ExamPaperSaveReqVO createReqVO);

    /**
     * 更新试卷的基本信息，只支持草稿
     *
     * @param updateReqVO 更新信息
     */
    void updatePaper(@Valid ExamPaperSaveReqVO updateReqVO);

    /**
     * 更新试卷的大题、抽题规则与固定试题，只支持草稿
     *
     * @param updateReqVO 更新信息
     * @return 新的版本号
     */
    Integer updatePaperCompose(@Valid ExamPaperComposeSaveReqVO updateReqVO);

    /**
     * 更新试卷状态，只支持已发布与已停用之间的切换
     *
     * @param id 编号
     * @param status 状态
     */
    void updatePaperStatus(Long id, Integer status);

    /**
     * 发布试卷：冻结固定试题与随机候选题的快照，发布后不能修改
     *
     * @param id 编号
     * @param version 版本号
     */
    void publishPaper(Long id, Integer version);

    /**
     * 复制试卷，生成新的草稿
     *
     * @param id 编号
     * @return 复制结果
     */
    ExamPaperCopyRespVO copyPaper(Long id);

    /**
     * 删除试卷
     *
     * @param id 编号
     */
    void deletePaper(Long id);

    /**
     * 校验试卷存在，且已发布
     *
     * @param id 编号
     * @return 试卷
     */
    ExamPaperDO validatePaperPublished(Long id);

    /**
     * 查询试卷
     *
     * @param id 编号
     * @return 试卷
     */
    ExamPaperDO getPaper(Long id);

    /**
     * 查询试卷的组卷信息
     *
     * @param id 编号
     * @return 组卷信息
     */
    ExamPaperComposeRespVO getPaperCompose(Long id);

    /**
     * 查询试卷分页
     *
     * @param pageReqVO 分页查询
     * @return 试卷分页
     */
    PageResult<ExamPaperDO> getPaperPage(ExamPaperPageReqVO pageReqVO);

    /**
     * 查询已发布的试卷列表
     *
     * @return 试卷列表
     */
    List<ExamPaperDO> getPublishedPaperList();

    /**
     * 查询试卷列表
     *
     * @param ids 编号数组
     * @return 试卷列表
     */
    List<ExamPaperDO> getPaperList(Collection<Long> ids);

    /**
     * 查询试卷 Map
     *
     * @param ids 编号数组
     * @return 试卷 Map
     */
    default Map<Long, ExamPaperDO> getPaperMap(Collection<Long> ids) {
        return convertMap(getPaperList(ids), ExamPaperDO::getId);
    }

    /**
     * 查询抽题规则的可用余量
     *
     * @param reqVO 查询条件
     * @return 可用余量列表，顺序与规则一致
     */
    List<ExamPaperRuleStockRespVO> getPaperRuleStockList(@Valid ExamPaperRuleStockReqVO reqVO);

    /**
     * 查询试卷预览
     *
     * @param id 编号
     * @param seed 抽题种子，为空时随机生成
     * @param withAnswer 是否包含答案与解析
     * @return 预览
     */
    ExamPaperPreviewRespVO getPaperPreview(Long id, Long seed, Boolean withAnswer);

    /**
     * 按种子生成一份试卷的试题，包含快照；按大题顺序、题目顺序排列
     *
     * @param paper 试卷
     * @param seed 抽题种子
     * @return 试卷试题列表
     */
    List<ExamPaperQuestionDO> drawPaperQuestionList(ExamPaperDO paper, long seed);

    /**
     * 查询试卷使用的、已开放刷题的题库列表
     *
     * @param id 编号
     * @return 题库列表
     */
    List<ExamBankDO> getPracticeBankListByPaperId(Long id);

    /**
     * 查询试卷中的指定试题，包含固定题与随机候选题
     *
     * @param id 编号
     * @param questionIds 试题编号数组
     * @return 试卷试题列表，包含快照
     */
    List<ExamPaperQuestionDO> getPaperQuestionList(Long id, Collection<Long> questionIds);

    /**
     * 查询使用试题的试卷数量
     *
     * @param questionId 试题编号
     * @return 数量
     */
    Long getPaperCountByQuestionId(Long questionId);

    /**
     * 查询使用题库的抽题规则数量
     *
     * @param bankId 题库编号
     * @return 数量
     */
    Long getPaperRuleCountByBankId(Long bankId);

    /**
     * 查询使用知识点的抽题规则数量
     *
     * @param knowledgeIds 知识点编号数组
     * @return 知识点编号与规则数量的映射
     */
    Map<Long, Long> getPaperRuleCountMapByKnowledgeIds(Collection<Long> knowledgeIds);

    /**
     * 查询分类下的试卷数量
     *
     * @param categoryIds 分类编号数组
     * @return 分类编号与试卷数量的映射
     */
    Map<Long, Long> getPaperCountMapByCategoryIds(Collection<Long> categoryIds);

}

package cn.iocoder.yudao.module.survey.service.answer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerColumnRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerDetailRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerExportReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveyFormQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveyFormRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerQueryBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyCollectStateRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyExportFileRespBO;
import cn.iocoder.yudao.module.survey.util.SurveyPrivacyUtils;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;

// TODO @AI：是不是 service 实现类详细写？
/**
 * 答卷【读】Service 接口：答卷查询、导出，以及公开填报与内部填报共用的收集状态、表单与名额
 *
 * 管理端查询统一返回隐藏身份后的 VO，参见 {@link SurveyPrivacyUtils#hideIdentity(SurveyAnswerDO)}
 *
 * @author 芋道源码
 */
public interface SurveyAnswerQueryService {

    // ========== 答卷查询 ==========

    /**
     * 获得答卷分页；带题目条件时只查有效答卷
     *
     * @param pageReqVO 分页查询
     * @param userId 用户编号
     * @return 答卷分页
     */
    PageResult<SurveyAnswerRespVO> getAnswerPage(SurveyAnswerPageReqVO pageReqVO, Long userId);

    /**
     * 获得答卷详情，按答卷所属版本还原内容与测评结果
     *
     * @param id 答卷编号
     * @param userId 用户编号
     * @return 答卷详情；答卷不存在时返回 null
     */
    SurveyAnswerDetailRespVO getAnswer(Long id, Long userId);

    /**
     * 按编号获得答卷详情列表，用于打印；不属于该问卷的编号会被忽略
     *
     * @param surveyId 问卷编号
     * @param ids 答卷编号列表
     * @param userId 用户编号
     * @return 答卷详情列表，不含上一份、下一份
     */
    List<SurveyAnswerDetailRespVO> getAnswerDetailList(Long surveyId, Collection<Long> ids, Long userId);

    /**
     * 获得答卷列表的题目列，覆盖历史版本已删除的题目，矩阵题按行展开
     *
     * @param surveyId 问卷编号
     * @param userId 用户编号
     * @return 题目列列表
     */
    List<SurveyAnswerColumnRespVO> getAnswerColumnList(Long surveyId, Long userId);

    // ========== 答卷导出 ==========

    /**
     * 导出答卷 Excel，列覆盖全部历史版本的题目
     *
     * @param reqVO 查询条件，忽略分页参数
     * @param userId 用户编号
     * @return 导出文件；为临时文件，由调用方输出后删除
     */
    SurveyExportFileRespBO exportAnswerExcel(SurveyAnswerExportReqVO reqVO, Long userId);

    /**
     * 导出答卷附件（文件上传、手写签名）压缩包
     *
     * @param surveyId 问卷编号
     * @param ids 答卷编号列表，为空时导出全部正式有效答卷
     * @param userId 用户编号
     * @return 导出文件；为临时文件，由调用方输出后删除
     */
    SurveyExportFileRespBO exportAnswerAttachment(Long surveyId, Collection<Long> ids, Long userId);

    // ========== 填报表单 ==========

    /**
     * 获得收集状态
     *
     * @param survey 问卷
     * @return 收集状态
     */
    SurveyCollectStateRespBO getCollectState(SurveyDO survey);

    /**
     * 校验问卷正在收集
     *
     * @param survey 问卷
     */
    // TODO @AI：如果我们后续改成 share，是不是相关的 Open 都需要改掉了。
    void validateOpen(SurveyDO survey);

    /**
     * 获得填报表单
     *
     * @param survey 问卷
     * @return 填报表单
     */
    SurveyFormRespVO getForm(SurveyDO survey);

    /**
     * 获得名额余量
     *
     * @param survey 问卷
     * @return 名额余量
     */
    SurveyFormQuotaRespVO getFormQuota(SurveyDO survey);

    /**
     * 获得单文件上传上限，不超过服务端的请求大小上限
     *
     * @return 上限，单位：MB
     */
    Integer getMaxUploadMb();

    // ========== 供模块内其它 Service 查询，不校验权限 ==========

    /**
     * 判断问卷的答卷是否按匿名处理：最新版本匿名，或存在按匿名版本提交的答卷
     *
     * @param surveyId 问卷编号
     * @return 是否匿名
     */
    boolean isAnonymousSurvey(Long surveyId);

    /**
     * 校验答卷存在
     *
     * @param id 答卷编号
     * @return 答卷
     */
    SurveyAnswerDO validateAnswerExists(Long id);

    /**
     * 获得员工在某问卷的答卷列表，只返回提交标识、提交时间、总分、状态
     *
     * @param surveyId 问卷编号
     * @param userId 用户编号
     * @return 答卷列表，按编号倒序
     */
    List<SurveyAnswerDO> getAnswerListBySurveyIdAndUserId(Long surveyId, Long userId);

    /**
     * 按提交标识获得员工本人的答卷
     *
     * @param surveyId 问卷编号
     * @param clientAnswerId 提交标识
     * @param userId 用户编号
     * @return 答卷，不存在时返回 null
     */
    SurveyAnswerDO getAnswerByClientAnswerId(Long surveyId, String clientAnswerId, Long userId);

    /**
     * 分批读取答卷并在内存中匹配，取到指定数量为止
     *
     * @param query 查询条件
     * @param predicate 匹配逻辑，入参为答卷、答卷所属版本的问卷内容
     * @param limit 数量上限
     * @return 匹配的答卷列表，按编号倒序
     */
    List<SurveyAnswerDO> getMatchedAnswerList(SurveyAnswerQueryBO query, BiPredicate<SurveyAnswerDO, SurveySchema> predicate,
                                              int limit);

    /**
     * 分批遍历问卷的有效答卷，按编号倒序
     *
     * @param surveyId 问卷编号
     * @param consumer 处理逻辑，入参为答卷、答卷所属版本的问卷内容
     */
    void forEachValidAnswer(Long surveyId, BiConsumer<SurveyAnswerDO, SurveySchema> consumer);

    /**
     * 获得被答卷引用的填报对象编号；包含作废的答卷，它们还可以恢复
     *
     * @param surveyId 问卷编号
     * @param respondentIds 填报对象编号列表
     * @return 被引用的填报对象编号
     */
    Set<Long> getAnsweredRespondentIds(Long surveyId, Collection<Long> respondentIds);

}

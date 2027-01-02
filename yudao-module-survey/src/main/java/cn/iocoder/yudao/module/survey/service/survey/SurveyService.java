package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiFormulaReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiFormulaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateStreamRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyDraftSaveReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyPublishCheckRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyQuestionImportExcelVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyQuestionImportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateChannelsReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateCollectReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateEvaluationReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateReportShareReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateShareQueriesReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateSyncApiReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateWebhooksReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveyWordTemplateRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyCreateFromTemplateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyCreateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyExportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyStatusCountRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyTransferOwnerReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyUpdateReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyPortalRespBO;
import jakarta.validation.Valid;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 问卷 Service 接口
 *
 * @author 芋道源码
 */
public interface SurveyService {

    /**
     * 创建问卷
     *
     * @param createReqVO 创建信息
     * @param userId 用户编号
     * @return 问卷编号
     */
    Long createSurvey(@Valid SurveyCreateReqVO createReqVO, Long userId);

    /**
     * 使用模板创建问卷
     *
     * @param createReqVO 创建信息
     * @param userId 用户编号
     * @return 问卷编号
     */
    Long createSurveyFromTemplate(@Valid SurveyCreateFromTemplateReqVO createReqVO, Long userId);

    /**
     * 复制问卷为新的草稿；不含访问密码、Webhook、公开查询与填报对象
     *
     * @param id 问卷编号
     * @param userId 用户编号
     * @return 新问卷编号
     */
    Long copySurvey(Long id, Long userId);

    /**
     * 更新问卷基础信息
     *
     * @param updateReqVO 更新信息
     * @param userId 用户编号
     */
    void updateSurvey(@Valid SurveyUpdateReqVO updateReqVO, Long userId);

    /**
     * 批量移动问卷到分组，需要每份问卷的编辑权限
     *
     * @param ids 问卷编号列表
     * @param groupId 分组编号，为空表示未分组
     * @param userId 用户编号
     */
    void updateSurveyListGroupId(Collection<Long> ids, Long groupId, Long userId);

    /**
     * 将分组下的问卷移到未分组，包含回收站内的问卷
     *
     * @param groupId 分组编号
     */
    void updateSurveyListGroupIdNullByGroupId(Long groupId);

    /**
     * 暂停收集
     *
     * @param id 问卷编号
     * @param userId 用户编号
     */
    void pauseSurvey(Long id, Long userId);

    /**
     * 继续收集
     *
     * @param id 问卷编号
     * @param userId 用户编号
     */
    void resumeSurvey(Long id, Long userId);

    /**
     * 转交负责人
     *
     * @param reqVO 转交信息
     * @param userId 用户编号
     */
    void transferSurveyOwner(@Valid SurveyTransferOwnerReqVO reqVO, Long userId);

    /**
     * 将问卷移入回收站
     *
     * @param id 问卷编号
     * @param userId 用户编号
     */
    void deleteSurvey(Long id, Long userId);

    /**
     * 从回收站恢复问卷
     *
     * @param id 问卷编号
     * @param userId 用户编号
     */
    void restoreSurvey(Long id, Long userId);

    /**
     * 从回收站批量恢复问卷；任一问卷不在回收站或无权限时，全部不恢复
     *
     * @param ids 问卷编号列表
     * @param userId 用户编号
     */
    void restoreSurveyList(List<Long> ids, Long userId);

    /**
     * 彻底删除回收站内的问卷及其全部数据；均为逻辑删除，之后不能再恢复
     *
     * @param id 问卷编号
     * @param title 用户输入的问卷标题，用于二次确认
     * @param userId 用户编号
     */
    void deleteSurveyPermanently(Long id, String title, Long userId);

    /**
     * 获得问卷，要求可见权限；不存在时抛出异常
     *
     * @param id 问卷编号
     * @param userId 用户编号
     * @return 问卷
     */
    SurveyDO getSurvey(Long id, Long userId);

    /**
     * 校验问卷存在，且不在回收站；不校验权限
     *
     * @param id 问卷编号
     * @return 问卷
     */
    SurveyDO validateSurveyExists(Long id);

    /**
     * 锁定问卷，使同一问卷的并发修改依次执行；须在事务内调用，且早于任何查询，之后才能读到最新数据
     *
     * @param id 问卷编号
     */
    void lockSurvey(Long id);

    /**
     * 获得问卷列表，不含回收站中的问卷；不校验权限
     *
     * @param ids 问卷编号列表
     * @return 问卷列表
     */
    List<SurveyDO> getSurveyList(Collection<Long> ids);

    /**
     * 获得问卷分页
     *
     * @param pageReqVO 分页查询
     * @param userId 用户编号
     * @return 问卷分页
     */
    PageResult<SurveyDO> getSurveyPage(SurveyPageReqVO pageReqVO, Long userId);

    /**
     * 获得各状态的问卷数量，忽略查询条件中的状态
     *
     * @param reqVO 查询条件
     * @param userId 用户编号
     * @return 各状态的数量
     */
    SurveyStatusCountRespVO getSurveyStatusCount(SurveyPageReqVO reqVO, Long userId);

    /**
     * 获得用户最近更新的问卷列表
     *
     * @param status 状态，可为空
     * @param limit 数量
     * @param userId 用户编号
     * @return 问卷列表
     */
    List<SurveyDO> getRecentSurveyList(Integer status, int limit, Long userId);

    /**
     * 获得各分组的问卷数量，不含未分组与回收站内的问卷
     *
     * @return 数量 Map，Key 为分组编号
     */
    Map<Long, Integer> getSurveyCountMapByGroupId();

    /**
     * 拼装问卷列表，补充负责人、权限级别、未发布修改与匿名锁定标记
     *
     * @param surveys 问卷列表
     * @param userId 用户编号
     * @return 问卷 VO 列表，顺序同 surveys
     */
    List<SurveyRespVO> buildSurveyVOList(List<SurveyDO> surveys, Long userId);

    // ========== 草稿与发布 ==========

    /**
     * 保存草稿；草稿已被他人修改时抛出异常，不覆盖对方的内容
     *
     * @param saveReqVO 草稿信息
     * @param userId 用户编号
     * @return 最新的草稿修订号
     */
    Integer saveDraft(@Valid SurveyDraftSaveReqVO saveReqVO, Long userId);

    /**
     * 将历史版本的标题、说明与内容恢复为草稿；不影响投放设置与匿名设置
     *
     * @param surveyId 问卷编号
     * @param version 版本号
     * @param draftRevision 被覆盖的草稿修订号，与最新修订号不一致时抛出异常；为空表示不校验
     * @param userId 用户编号
     * @return 最新的草稿修订号
     */
    Integer restoreDraft(Long surveyId, Integer version, Integer draftRevision, Long userId);

    /**
     * 发布前检查
     *
     * @param id 问卷编号
     * @param userId 用户编号
     * @return 阻断发布的错误，为空表示可以发布
     */
    List<SurveyPublishCheckRespVO> checkPublish(Long id, Long userId);

    /**
     * 发布草稿为不可变版本；草稿状态的问卷开始收集，已暂停的保持暂停
     * <p>
     * 没有未发布的修改时抛出异常，不产生内容相同的版本
     *
     * @param id 问卷编号
     * @param draftRevision 待发布的草稿修订号，与最新修订号不一致时抛出异常；为空表示不校验
     * @param userId 用户编号
     * @return 新的线上版本号
     */
    Integer publish(Long id, Integer draftRevision, Long userId);

    // ========== 投放设置，各分区独立保存，同一分区以最后保存的为准 ==========

    /**
     * 获得投放设置，密码、地址与密钥均已脱敏
     *
     * @param surveyId 问卷编号
     * @param userId 用户编号
     * @return 投放设置；只读权限时不返回 Webhook 与公开查询
     */
    SurveySettingRespVO getSurveySetting(Long surveyId, Long userId);

    /**
     * 判断当前租户是否已配置可用的微信公众号，用于微信授权填报；查询失败时返回 false
     *
     * @return 是否已配置
     */
    boolean isWechatMpConfigured();

    /**
     * 更新收集设置
     *
     * @param updateReqVO 更新信息
     * @param userId 用户编号
     */
    void updateCollect(@Valid SurveySettingUpdateCollectReqVO updateReqVO, Long userId);

    /**
     * 上传 Word 套打模板，并保存到收集设置；已有模板时替换
     *
     * @param surveyId 问卷编号
     * @param file 模板文件，.docx 格式
     * @param userId 用户编号
     * @return 模板地址与文件名
     */
    SurveyWordTemplateRespVO uploadWordTemplate(Long surveyId, MultipartFile file, Long userId);

    /**
     * 生成 Word 套打的示例模板，按线上版本的题目生成；尚未发布时使用草稿
     *
     * @param surveyId 问卷编号
     * @param userId 用户编号
     * @return .docx 文件内容
     */
    byte[] getWordPrintSample(Long surveyId, Long userId);

    /**
     * 更新测评设置，写入草稿
     *
     * @param updateReqVO 更新信息
     * @param userId 用户编号
     */
    void updateEvaluation(@Valid SurveySettingUpdateEvaluationReqVO updateReqVO, Long userId);

    /**
     * 更新投放渠道
     *
     * @param updateReqVO 更新信息
     * @param userId 用户编号
     */
    void updateChannels(@Valid SurveySettingUpdateChannelsReqVO updateReqVO, Long userId);

    /**
     * 更新 Webhook 列表
     *
     * @param updateReqVO 更新信息
     * @param userId 用户编号
     */
    void updateWebhooks(@Valid SurveySettingUpdateWebhooksReqVO updateReqVO, Long userId);

    /**
     * 更新公开查询列表
     *
     * @param updateReqVO 更新信息
     * @param userId 用户编号
     */
    void updateShareQueries(@Valid SurveySettingUpdateShareQueriesReqVO updateReqVO, Long userId);

    /**
     * 更新开放数据同步 API；首次开启或要求重置时生成密钥
     *
     * @param updateReqVO 更新信息
     * @param userId 用户编号
     */
    void updateSyncApi(@Valid SurveySettingUpdateSyncApiReqVO updateReqVO, Long userId);

    /**
     * 更新公开统计报表
     *
     * @param updateReqVO 更新信息
     * @param userId 用户编号
     */
    void updateReportShare(@Valid SurveySettingUpdateReportShareReqVO updateReqVO, Long userId);

    // ========== 导入导出 ==========

    /**
     * 导出问卷，只包含标题、简介与内容
     *
     * @param id     问卷编号
     * @param userId 用户编号
     * @return 导出内容
     */
    SurveyExportRespVO exportSurvey(Long id, Long userId);

    /**
     * 导入问卷，创建为新的草稿
     *
     * @param json    导出的 JSON 内容
     * @param groupId 分组编号，可为空
     * @param userId  用户编号
     * @return 问卷编号
     */
    Long importSurvey(String json, Long groupId, Long userId);

    /**
     * 获得题目导入模板的示例数据
     *
     * @return 示例数据
     */
    List<SurveyQuestionImportExcelVO> getQuestionImportTemplateList();

    /**
     * 解析 Excel 题目；只返回结果，不保存
     *
     * @param id     问卷编号
     * @param list   Excel 数据
     * @param userId 用户编号
     * @return 题目与逐行错误
     */
    SurveyQuestionImportRespVO parseQuestionExcel(Long id, List<SurveyQuestionImportExcelVO> list, Long userId);

    // ========== AI 生成 ==========

    /**
     * AI 生成题目；只返回结果供预览，不保存
     *
     * @param reqVO 生成信息
     * @param userId 用户编号
     * @return 题目
     */
    SurveyAiGenerateRespVO generateByAi(@Valid SurveyAiGenerateReqVO reqVO, Long userId);

    /**
     * AI 流式生成题目；只返回结果供预览，不保存
     *
     * 权限与配置不满足时直接抛出异常；开始生成后的失败，以错误结果作为最后一段返回
     *
     * @param reqVO 生成信息
     * @param userId 用户编号
     * @return 逐段返回的正文与思考内容，最后一段为完整题目
     */
    Flux<CommonResult<SurveyAiGenerateStreamRespVO>> generateByAiStream(@Valid SurveyAiGenerateReqVO reqVO, Long userId);

    /**
     * AI 生成公式；只返回结果供填入，不保存
     *
     * @param reqVO 公式需求
     * @param userId 用户编号
     * @return 公式
     */
    SurveyAiFormulaRespVO generateFormulaByAi(@Valid SurveyAiFormulaReqVO reqVO, Long userId);

    // ========== 供模块内其它 Service 调用，不校验权限 ==========

    /**
     * 获得不在回收站中的问卷
     *
     * @param id 问卷编号
     * @return 问卷；不存在或在回收站中时返回 null
     */
    SurveyDO getActiveSurvey(Long id);

    /**
     * 校验问卷已发布，且为内部填写
     *
     * @param id 问卷编号
     * @return 问卷
     */
    SurveyDO validateInternalSurvey(Long id);

    /**
     * 按短码获得问卷；短码全局唯一，跨租户查询由调用方负责
     *
     * @param code 问卷短码
     * @return 问卷，不存在时返回 null
     */
    SurveyDO getSurveyByCode(String code);

    /**
     * 获得员工待填的内部问卷分页，临期优先
     *
     * @param pageParam 分页参数
     * @param userId 用户编号
     * @return 待填问卷分页
     */
    PageResult<SurveyPortalRespBO> getTodoSurveyPage(PageParam pageParam, Long userId);

    /**
     * 获得员工已填的问卷分页
     *
     * @param pageParam 分页参数
     * @param userId 用户编号
     * @return 已填问卷分页
     */
    PageResult<SurveyPortalRespBO> getDoneSurveyPage(PageParam pageParam, Long userId);

    /**
     * 获得用户负责或协作的问卷数量，不含回收站中的问卷；超级管理员同样只统计自己的
     *
     * @param userId 用户编号
     * @param status 状态，枚举 {@link SurveyStatusEnum}；为空时统计全部
     * @return 问卷数量
     */
    Long getHomeSurveyCount(Long userId, Integer status);

    /**
     * 获得用户负责或协作的问卷的回收总量，不含回收站中的问卷
     *
     * @param userId 用户编号
     * @param collaboratedSurveyIds 用户协作的问卷编号；为空时只统计负责的问卷
     * @return 回收总量
     */
    Long getHomeAnswerCount(Long userId, Collection<Long> collaboratedSurveyIds);

    /**
     * 浏览数加 1
     *
     * @param id 问卷编号
     */
    void increaseViewCount(Long id);

    /**
     * 提交答卷时，校验问卷仍在收集，并将回收总量加 1；不能提交时抛出异常
     * <p>
     * 须在答卷事务内调用
     *
     * @param id 问卷编号
     * @param anonymous 答卷是否匿名，须与问卷当前设置一致
     * @param screened 是否甄别淘汰；淘汰的答卷只校验，不计总量
     */
    void updateAnswerCountForSubmit(Long id, Boolean anonymous, boolean screened);

    /**
     * 后台补录答卷时，将回收总量加 1，不要求正在收集；总量已满时抛出异常
     * <p>
     * 须在答卷事务内调用
     *
     * @param id 问卷编号
     */
    void updateAnswerCountForCreate(Long id);

    /**
     * 恢复答卷时，将回收总量加 1，不要求正在收集；总量已满时抛出异常
     * <p>
     * 须在答卷事务内调用
     *
     * @param id 问卷编号
     */
    void updateAnswerCountForRestore(Long id);

    /**
     * 作废或删除有效答卷时，将回收总量减 1
     * <p>
     * 须在答卷事务内调用
     *
     * @param id 问卷编号
     */
    void decreaseAnswerCount(Long id);

}

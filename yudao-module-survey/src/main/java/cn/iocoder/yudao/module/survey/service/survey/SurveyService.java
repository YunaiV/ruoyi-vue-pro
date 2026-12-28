package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyDraftSaveReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyPublishCheckRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyQuestionImportExcelVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyQuestionImportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateChannelsReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateCollectReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateEvaluationReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdatePublicQueriesReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateWebhooksReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateWebhooksRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyCreateFromTemplateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyCreateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyExportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyStatusCountRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyTransferOwnerReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyUpdateReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyMyRespBO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

// TODO @AI：service 接口 ，一般情况下，不写的太详细；“问卷主档、草稿与发布、投放设置、导入导出与 AI 生题”；agents md 加下；
/**
 * 问卷 Service 接口：问卷主档、草稿与发布、投放设置、导入导出与 AI 生题
 *
 * @author 芋道源码
 */
public interface SurveyService {

    // TODO @AI：这种 length 之类，和 DO 相关的，放到 DO 里；agents md 加下；
    /**
     * 问卷标题的最大长度
     */
    int TITLE_MAX_LENGTH = 200;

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
     * 获得问卷列表，不含 content 与投放设置；不校验权限
     *
     * @param ids 问卷编号列表
     * @return 问卷列表
     */
    List<SurveyDO> getSurveyList(Collection<Long> ids);

    /**
     * 获得问卷分页，不含 content 与投放设置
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
     * 获得用户最近编辑的问卷列表，不含 content 与投放设置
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
     * 获得匿名设置已锁定的问卷编号，即存在任意答卷（含作废与已删除）的问卷
     *
     * @param ids 问卷编号列表
     * @return 已锁定的问卷编号
     */
    Set<Long> getAnonymousLockedSurveyIds(Collection<Long> ids);

    // ========== 草稿与发布 ==========

    /**
     * 保存草稿；多人同时编辑时，以最后保存的为准
     *
     * @param saveReqVO 草稿信息
     * @param userId 用户编号
     */
    void saveDraft(@Valid SurveyDraftSaveReqVO saveReqVO, Long userId);

    /**
     * 将历史版本的标题、说明与内容恢复为草稿；不影响投放设置与匿名设置
     *
     * @param surveyId 问卷编号
     * @param version 版本号
     * @param userId 用户编号
     */
    void restoreDraft(Long surveyId, Integer version, Long userId);

    /**
     * 获得有未发布修改的问卷编号，尚未发布的问卷也算
     *
     * @param ids 问卷编号列表
     * @return 问卷编号列表
     */
    Set<Long> getUnpublishedChangeSurveyIds(Collection<Long> ids);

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
     * @param userId 用户编号
     * @return 新的线上版本号
     */
    Integer publish(Long id, Long userId);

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
     * 更新收集设置
     *
     * @param updateReqVO 更新信息
     * @param userId 用户编号
     */
    void updateCollect(@Valid SurveySettingUpdateCollectReqVO updateReqVO, Long userId);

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
     * @return 本次新生成的签名密钥
     */
    SurveySettingUpdateWebhooksRespVO updateWebhooks(@Valid SurveySettingUpdateWebhooksReqVO updateReqVO, Long userId);

    /**
     * 更新公开查询列表
     *
     * @param updateReqVO 更新信息
     * @param userId 用户编号
     */
    void updatePublicQueries(@Valid SurveySettingUpdatePublicQueriesReqVO updateReqVO, Long userId);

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

    // ========== AI 生题 ==========

    /**
     * 按阶段生成大纲或题目；只返回结果，不保存
     *
     * @param reqVO 生成信息
     * @param userId 用户编号
     * @return 大纲或题目
     */
    SurveyAiGenerateRespVO generateByAi(@Valid SurveyAiGenerateReqVO reqVO, Long userId);

    // ========== 供模块内其它 Service 调用，不校验权限 ==========

    /**
     * 获得不在回收站中的问卷
     *
     * @param id 问卷编号
     * @return 问卷；不存在或在回收站中时返回 null
     */
    SurveyDO getActiveSurvey(Long id);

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
    PageResult<SurveyMyRespBO> getTodoSurveyPage(PageParam pageParam, Long userId);

    /**
     * 获得员工已填的问卷分页
     *
     * @param pageParam 分页参数
     * @param userId 用户编号
     * @return 已填问卷分页
     */
    PageResult<SurveyMyRespBO> getDoneSurveyPage(PageParam pageParam, Long userId);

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

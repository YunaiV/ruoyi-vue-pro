package cn.iocoder.yudao.module.survey.service.answer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerColumnRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerDetailRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerExportReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerRecyclePageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerRecycleRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerWordExportReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncAnswerPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.portal.vo.SurveyPortalDeptSimpleRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.portal.vo.SurveyPortalUserSimpleRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerQueryReqBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyCollectStateRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyExportFileRespBO;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

/**
 * 答卷【读】Service 接口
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

    /**
     * 获得回收站的答卷分页，最近删除的排在最前；仅负责人或管理员可查看
     *
     * @param pageReqVO 分页查询
     * @param userId 用户编号
     * @return 答卷分页
     */
    PageResult<SurveyAnswerRecycleRespVO> getAnswerRecyclePage(SurveyAnswerRecyclePageReqVO pageReqVO, Long userId);

    // ========== 答卷导出 ==========

    /**
     * 导出答卷 Excel，列覆盖全部历史版本的题目
     *
     * @param reqVO 导出条件，忽略分页参数
     * @param userId 用户编号
     * @return 导出文件；为临时文件，由调用方输出后删除
     */
    SurveyExportFileRespBO exportAnswerExcel(SurveyAnswerExportReqVO reqVO, Long userId);

    /**
     * 导出答卷 CSV，内容同 Excel，两级表头合并为一行
     *
     * @param reqVO 导出条件，忽略分页参数
     * @param userId 用户编号
     * @return 导出文件；为临时文件，由调用方输出后删除
     */
    SurveyExportFileRespBO exportAnswerCsv(SurveyAnswerExportReqVO reqVO, Long userId);

    /**
     * 导出答卷 Excel 与附件的压缩包；没有附件时只包含 Excel
     *
     * @param reqVO 导出条件，忽略分页参数
     * @param userId 用户编号
     * @return 导出文件；为临时文件，由调用方输出后删除
     */
    SurveyExportFileRespBO exportAnswerBundle(SurveyAnswerExportReqVO reqVO, Long userId);

    /**
     * 导出答卷的 SPSS 压缩包，包含数据文件 data.csv 与语法脚本 import.sps；选项固定输出编码，忽略按分值导出与多选题展开
     *
     * @param reqVO 导出条件，忽略分页参数
     * @param userId 用户编号
     * @return 导出文件；为临时文件，由调用方输出后删除
     */
    SurveyExportFileRespBO exportAnswerSpss(SurveyAnswerExportReqVO reqVO, Long userId);

    /**
     * 按问卷的 Word 模板套打答卷；一份时为 .docx 文件，多份时为压缩包
     *
     * @param reqVO 问卷编号与答卷编号列表
     * @param userId 用户编号
     * @return 导出文件；为临时文件，由调用方输出后删除
     */
    SurveyExportFileRespBO exportAnswerWord(SurveyAnswerWordExportReqVO reqVO, Long userId);

    /**
     * 导出答卷附件（文件上传、手写签名）压缩包，使用默认命名
     *
     * @param surveyId 问卷编号
     * @param ids 答卷编号列表，为空时导出全部正式有效答卷
     * @param userId 用户编号
     * @return 导出文件；为临时文件，由调用方输出后删除
     */
    default SurveyExportFileRespBO exportAnswerAttachment(Long surveyId, Collection<Long> ids, Long userId) {
        return exportAnswerAttachment(surveyId, ids, null, userId);
    }

    /**
     * 导出答卷附件（文件上传、手写签名）压缩包
     *
     * @param surveyId 问卷编号
     * @param ids 答卷编号列表，为空时导出全部正式有效答卷
     * @param attachmentNameTemplate 附件命名模板，为空时使用默认命名
     * @param userId 用户编号
     * @return 导出文件；为临时文件，由调用方输出后删除
     */
    SurveyExportFileRespBO exportAnswerAttachment(Long surveyId, Collection<Long> ids, String attachmentNameTemplate,
                                                  Long userId);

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
    void validateShareOpen(SurveyDO survey);

    /**
     * 判断公开填报时是否需要滑块验证；设置了触发次数时，同一 IP 提交达到该次数后才需要
     *
     * @param survey 问卷
     * @param userIp 用户 IP
     * @return 是否需要
     */
    boolean isCaptchaRequired(SurveyDO survey, String userIp);

    /**
     * 判断设备在当前周期内是否已达到填写次数上限；用于打开问卷时提前提示，提交时仍会占用次数
     *
     * @param survey 问卷
     * @param deviceId 设备标识
     * @return 是否已达到上限；没有开启单设备限填时返回 false
     */
    boolean isDeviceLimited(SurveyDO survey, String deviceId);

    /**
     * 判断微信号在当前周期内是否已达到填写次数上限；用于获取表单时提前提示，提交时仍会占用次数
     *
     * @param survey 问卷
     * @param openid 微信 openid
     * @return 是否已达到上限；没有开启单微信号限填时返回 false
     */
    boolean isWechatLimited(SurveyDO survey, String openid);

    /**
     * 获得填报表单，不识别填写人，不返回预填答案
     *
     * @param survey 问卷
     * @return 填报表单
     */
    SurveyFormRespVO getForm(SurveyDO survey);

    /**
     * 获得填报表单，并按填写人返回预填答案；优先取云端暂存草稿，其次取上次提交的有效答卷
     *
     * @param survey 问卷
     * @param userId 内部员工编号，公开填报为空
     * @param respondent 填报对象，可为空
     * @return 填报表单
     */
    default SurveyFormRespVO getForm(SurveyDO survey, Long userId, SurveyRespondentDO respondent) {
        return getForm(survey, userId, respondent, null);
    }

    /**
     * 获得填报表单，并按填写人返回预填答案；没有员工、填报对象身份时，按微信授权的 openid 识别
     *
     * @param survey 问卷
     * @param userId 内部员工编号，公开填报为空
     * @param respondent 填报对象，可为空
     * @param wechatOpenid 微信 openid，问卷没有开启微信授权时为空
     * @return 填报表单
     */
    SurveyFormRespVO getForm(SurveyDO survey, Long userId, SurveyRespondentDO respondent, String wechatOpenid);

    /**
     * 获得名额余量
     *
     * @param survey 问卷
     * @return 名额余量
     */
    SurveyFormQuotaRespVO getFormQuota(SurveyDO survey);

    /**
     * 按关键词搜索选择题当前可选的选项；调用前需完成身份校验
     *
     * @param survey 问卷
     * @param version 打开表单时的版本号，为空时使用线上版本
     * @param questionKey 题目 Key
     * @param keyword 关键词，为空时不过滤
     * @param limit 最多返回的数量
     * @return 选项列表
     */
    List<SurveyOption> searchOptionList(SurveyDO survey, Integer version, String questionKey, String keyword,
                                        Integer limit);

    /**
     * 获得成员选择题可选的用户：全部已启用的用户，不受当前用户的数据权限限制
     *
     * @return 用户列表，只包含编号、昵称与部门
     */
    List<SurveyPortalUserSimpleRespVO> getSimpleUserList();

    /**
     * 获得部门选择题可选的部门：全部已启用的部门，不受当前用户的数据权限限制
     *
     * @return 部门列表，只包含编号、名称与父部门编号
     */
    List<SurveyPortalDeptSimpleRespVO> getSimpleDeptList();

    /**
     * 获得单文件上传上限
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
     * 获得答卷的提交人名称：员工昵称、白名单姓名或微信昵称
     *
     * @param answer 答卷
     * @return 提交人名称；匿名答卷，或没有识别到提交人时返回 null
     */
    String getAnswerUserName(SurveyAnswerDO answer);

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
     * 获得数据同步 API 的有效答卷分页，匿名答卷已隐藏身份
     *
     * @param surveyId 问卷编号
     * @param pageReqVO 分页查询
     * @return 答卷分页，顺序同答卷列表
     */
    PageResult<SurveyOpenSyncAnswerRespVO> getSyncAnswerPage(Long surveyId, SurveyOpenSyncAnswerPageReqVO pageReqVO);

    /**
     * 分批读取答卷并在内存中匹配，取到指定数量为止
     *
     * @param query 查询条件
     * @param predicate 匹配逻辑，入参为答卷、答卷所属版本的问卷内容
     * @param limit 数量上限
     * @return 匹配的答卷列表，按编号倒序
     */
    List<SurveyAnswerDO> getMatchedAnswerList(SurveyAnswerQueryReqBO query, BiPredicate<SurveyAnswerDO, SurveySchema> predicate,
                                              int limit);

    /**
     * 分批遍历问卷的有效答卷，按编号倒序
     *
     * @param surveyId 问卷编号
     * @param consumer 处理逻辑，入参为答卷、答卷所属版本的问卷内容
     */
    default void forEachValidAnswer(Long surveyId, BiConsumer<SurveyAnswerDO, SurveySchema> consumer) {
        forEachValidAnswer(surveyId, null, consumer);
    }

    /**
     * 分批遍历问卷指定渠道的有效答卷，按编号倒序
     *
     * 匿名问卷不公开渠道，由调用方负责忽略渠道条件
     *
     * @param surveyId 问卷编号
     * @param channelCode 渠道码，为空时不限
     * @param consumer 处理逻辑，入参为答卷、答卷所属版本的问卷内容
     */
    void forEachValidAnswer(Long surveyId, String channelCode, BiConsumer<SurveyAnswerDO, SurveySchema> consumer);

    /**
     * 分批遍历符合条件的答卷，按编号倒序；不返回答案，用于只看基本信息的统计
     *
     * @param query 查询条件
     * @param consumer 处理逻辑，入参为一批答卷
     */
    void forEachSimpleAnswerBatch(SurveyAnswerQueryReqBO query, Consumer<List<SurveyAnswerDO>> consumer);

    /**
     * 获得问卷指定状态的答卷数量
     *
     * @param surveyId 问卷编号
     * @param status 状态，枚举 {@link SurveyAnswerStatusEnum}
     * @param beginTime 提交时间下限，为空时统计全部
     * @return 答卷数量
     */
    Long getAnswerCount(Long surveyId, Integer status, LocalDateTime beginTime);

    /**
     * 按渠道统计问卷的有效答卷数量，不含匿名答卷
     *
     * @param surveyId 问卷编号
     * @return 数量 Map，Key 为渠道码；没有答卷的渠道不返回
     */
    Map<String, Long> getAnswerCountMapByChannelCode(Long surveyId);

    /**
     * 按日统计用户负责或协作的问卷的有效答卷数量
     *
     * @param userId 用户编号
     * @param beginTime 提交时间下限
     * @return 数量 Map，Key 为日期，格式 yyyy-MM-dd；没有答卷的日期不返回
     */
    Map<String, Long> getAnswerCountMapByDay(Long userId, LocalDateTime beginTime);

    /**
     * 获得被答卷引用的填报对象编号；包含作废的答卷，它们还可以恢复
     *
     * @param surveyId 问卷编号
     * @param respondentIds 填报对象编号列表
     * @return 被引用的填报对象编号
     */
    Set<Long> getAnsweredRespondentIds(Long surveyId, Collection<Long> respondentIds);

}

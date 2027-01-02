package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyMailInviteSendReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyMailSubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentCreateUserListReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentExternalSaveReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentImportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentRemindReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentUnfilledCountRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentTypeEnum;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyRespondentSheetRespBO;
import jakarta.validation.Valid;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Map;

/**
 * 问卷填报对象 Service 接口
 *
 * @author 芋道源码
 */
public interface SurveyRespondentService {

    // ========== 管理 ==========

    /**
     * 获得填报对象分页；匿名问卷不返回提交次数与提交时间
     *
     * @param pageReqVO 分页查询
     * @param userId 用户编号
     * @return 填报对象分页
     */
    PageResult<SurveyRespondentRespVO> getRespondentPage(SurveyRespondentPageReqVO pageReqVO, Long userId);

    /**
     * 按用户、部门、岗位批量添加内部员工；部门与岗位按当前在职人员展开，之后入职的不会自动加入
     *
     * @param createReqVO 添加范围
     * @param userId 用户编号
     * @return 新加入名单的人数
     */
    Integer createUserRespondentList(@Valid SurveyRespondentCreateUserListReqVO createReqVO, Long userId);

    /**
     * 新增外部填报对象
     *
     * @param createReqVO 新增信息
     * @param userId 用户编号
     * @return 编号
     */
    Long createExternalRespondent(@Valid SurveyRespondentExternalSaveReqVO createReqVO, Long userId);

    /**
     * 更新外部填报对象，不影响已提交次数
     *
     * @param updateReqVO 更新信息
     * @param userId 用户编号
     */
    void updateExternalRespondent(@Valid SurveyRespondentExternalSaveReqVO updateReqVO, Long userId);

    /**
     * 批量移除填报对象；已提交过的保留记录并降级为自动登记，避免重新添加后绕过限次
     *
     * @param surveyId 问卷编号
     * @param ids 编号列表
     * @param userId 用户编号
     */
    void deleteRespondentList(Long surveyId, Collection<Long> ids, Long userId);

    /**
     * 删除问卷的全部填报对象
     *
     * @param surveyId 问卷编号
     */
    void deleteRespondentListBySurveyId(Long surveyId);

    // ========== 导入导出 ==========

    /**
     * 获得外部白名单的导入模板
     *
     * @param surveyId 问卷编号
     * @param userId 用户编号
     * @return 模板表格
     */
    SurveyRespondentSheetRespBO getImportTemplate(Long surveyId, Long userId);

    /**
     * 导入外部白名单；逐行处理，失败的行不影响其它行
     *
     * @param surveyId 问卷编号
     * @param updateSupport 凭证已存在时，是否更新姓名与邮箱
     * @param file Excel 文件
     * @param userId 用户编号
     * @return 导入结果
     */
    SurveyRespondentImportRespVO importRespondentList(Long surveyId, Boolean updateSupport,
                                                      MultipartFile file, Long userId);

    /**
     * 获得导出名单，凭证不打码；匿名问卷不含提交次数与提交时间
     *
     * @param reqVO 查询条件
     * @param userId 用户编号
     * @return 名单表格
     */
    SurveyRespondentSheetRespBO getExportSheet(SurveyRespondentPageReqVO reqVO, Long userId);

    // ========== 填报 ==========

    /**
     * 获得员工的填报对象
     *
     * @param surveyId 问卷编号
     * @param userId 用户编号
     * @return 填报对象，未登记时返回 null
     */
    SurveyRespondentDO getRespondentByUserId(Long surveyId, Long userId);

    /**
     * 校验员工在填报范围内；指定成员的问卷，已从名单移除的员工不能再填写
     *
     * @param survey 问卷
     * @param userId 用户编号
     * @return 填报对象；全员问卷中首次填写的员工返回 null
     */
    SurveyRespondentDO validateUserRespondent(SurveyDO survey, Long userId);

    /**
     * 获得外部填报对象
     *
     * @param surveyId 问卷编号
     * @param extKey 凭证
     * @return 填报对象，不存在时返回 null
     */
    SurveyRespondentDO getRespondentByExtKey(Long surveyId, String extKey);

    /**
     * 登记员工为填报对象，已存在时直接返回；用于全员可填的问卷，在提交事务外调用
     *
     * @param survey 问卷
     * @param userId 员工用户编号
     * @return 填报对象
     */
    SurveyRespondentDO ensureRespondentExists(SurveyDO survey, Long userId);

    /**
     * 登记微信填写人为填报对象，已存在时更新昵称，并修正历史数据的类型；只用于实名答卷
     * <p>
     * 须在答卷事务内、更新问卷之后调用，同一问卷的提交已经排队，同一微信号不会重复登记
     *
     * @param surveyId 问卷编号
     * @param openid 微信 openid
     * @param nickname 微信昵称，可为空
     * @return 填报对象编号
     */
    Long saveWechatRespondent(Long surveyId, String openid, String nickname);

    /**
     * 获得外部填报对象的展示名称：白名单为姓名，没有姓名时为打码后的凭证；微信用户为昵称
     *
     * @param ids 填报对象编号列表
     * @return 名称 Map，Key 为填报对象编号；内部员工，或微信用户没有昵称时不返回
     */
    Map<Long, String> getRespondentDisplayNameMap(Collection<Long> ids);

    /**
     * 获得微信填写人的 openid
     *
     * @param ids 填报对象编号列表
     * @return openid Map，Key 为填报对象编号；不是微信填写人时不返回
     */
    Map<Long, String> getWechatOpenidMap(Collection<Long> ids);

    /**
     * 获得管理员指定的填报对象数量，不含自动登记的
     *
     * @param surveyId 问卷编号
     * @param respondentType 填报对象类型，枚举 {@link SurveyRespondentTypeEnum}
     * @return 数量
     */
    Long getAssignedRespondentCount(Long surveyId, Integer respondentType);

    /**
     * 获得管理员指定且已提交过的填报对象数量
     *
     * @param surveyId 问卷编号
     * @param respondentType 填报对象类型，枚举 {@link SurveyRespondentTypeEnum}
     * @return 数量
     */
    Long getFilledRespondentCount(Long surveyId, Integer respondentType);

    /**
     * 记录填报对象首次访问表单的时间，只记录一次；匿名问卷不记录
     *
     * @param survey 问卷
     * @param respondent 填报对象；没有识别到填报对象时为空，不记录
     */
    void updateRespondentVisited(SurveyDO survey, SurveyRespondentDO respondent);

    /**
     * 登记 1 次提交；指定名单要求对象仍在名单内，超出限次时抛出异常
     * <p>
     * 须在答卷事务内调用
     *
     * @param survey 问卷
     * @param respondentId 填报对象编号
     * @param submitTime 提交时间
     */
    void increaseSubmitCount(SurveyDO survey, Long respondentId, LocalDateTime submitTime);

    /**
     * 恢复答卷时重新登记 1 次提交，不改变最后提交时间
     * <p>
     * 作废后对象可能被移除，又以新编号重新加入名单；此时按员工关联到新对象并重查上限，避免同一人留下多份有效答卷。
     * 外部对象移除后无法关联，不允许恢复。须在答卷事务内调用
     *
     * @param survey 问卷
     * @param respondentId 答卷原来的填报对象编号
     * @param userId 答卷的提交人编号，外部填写时为空
     * @return 实际登记的填报对象编号
     */
    Long increaseSubmitCountForRestore(SurveyDO survey, Long respondentId, Long userId);

    /**
     * 退回 1 次提交
     * <p>
     * 须在答卷事务内调用
     *
     * @param respondentId 填报对象编号
     */
    void decreaseSubmitCount(Long respondentId);

    // ========== 邀请与催填 ==========

    /**
     * 发送邮件邀请，逐人单发
     *
     * @param sendReqVO 收件范围
     * @param userId 用户编号
     * @return 提交结果
     */
    SurveyMailSubmitRespVO sendMailInvite(@Valid SurveyMailInviteSendReqVO sendReqVO, Long userId);

    /**
     * 获得内部问卷的未填人数；只返回人数，不返回名单
     *
     * @param surveyId 问卷编号
     * @param userId 用户编号
     * @return 未填人数
     */
    SurveyRespondentUnfilledCountRespVO getUnfilledCount(Long surveyId, Long userId);

    /**
     * 催填内部问卷未填的员工
     *
     * @param reqVO 催填信息
     * @param userId 用户编号
     * @return 提交结果
     */
    SurveyMailSubmitRespVO remindUnfilled(@Valid SurveyRespondentRemindReqVO reqVO, Long userId);

}

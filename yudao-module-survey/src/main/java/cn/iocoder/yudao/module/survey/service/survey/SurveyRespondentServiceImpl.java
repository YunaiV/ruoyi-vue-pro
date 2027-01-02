package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.object.PageUtils;
import cn.iocoder.yudao.framework.web.config.WebProperties;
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
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyRespondentMapper;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyAnswerDraftRedisDAO;
import cn.iocoder.yudao.module.survey.enums.MessageTemplateConstants;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentFillStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyFormatUtils;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryService;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyMailSendReqBO;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyRespondentSheetRespBO;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyUnfilledUserRespBO;
import cn.iocoder.yudao.module.survey.util.SurveyContentUtils;
import cn.iocoder.yudao.module.survey.util.SurveyRespondentUtils;
import cn.iocoder.yudao.module.survey.util.SurveyUrlUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.mail.MailSendApi;
import cn.iocoder.yudao.module.system.api.mail.dto.MailSendSingleToUserReqDTO;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserReqDTO;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.fesod.sheet.FesodSheet;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.*;

import static cn.hutool.core.date.DatePattern.NORM_DATETIME_FORMATTER;
import static cn.hutool.core.date.DatePattern.NORM_DATETIME_MINUTE_FORMATTER;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentRemindReqVO.CHANNEL_MAIL;
import static cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentRemindReqVO.CHANNEL_NOTIFY;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;

/**
 * 问卷填报对象 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class SurveyRespondentServiceImpl implements SurveyRespondentService {

    /**
     * 白名单导入模板的表头，导入时按此顺序校验
     */
    private static final List<String> IMPORT_HEADS = Arrays.asList("凭证（留空时自动生成）", "姓名", "邮箱");

    /**
     * 收件人没有姓名时的称呼，模板参数不能为空
     */
    private static final String DEFAULT_NAME = "您好";
    /**
     * 问卷没有结束时间时，通知中展示的截止时间
     */
    private static final String NO_END_TIME = "长期有效";

    @Resource
    private SurveyRespondentMapper respondentMapper;

    @Resource
    private SurveyAnswerDraftRedisDAO answerDraftRedisDAO;

    @Resource
    private SurveyPermissionService permissionService;
    @Resource
    private SurveyVersionService versionService;
    @Resource
    private SurveyAnswerQueryService answerQueryService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;
    @Resource
    private PermissionApi permissionApi;
    @Resource
    private MailSendApi mailSendApi;
    @Resource
    private NotifyMessageSendApi notifyMessageSendApi;

    @Resource
    private WebProperties webProperties;

    // ========== 管理 ==========

    @Override
    public PageResult<SurveyRespondentRespVO> getRespondentPage(SurveyRespondentPageReqVO pageReqVO, Long userId) {
        // 1. 校验
        SurveyDO survey = permissionService.validateSurveyReadable(pageReqVO.getSurveyId(), userId);
        validateRespondentType(pageReqVO.getType());
        boolean anonymous = Boolean.TRUE.equals(survey.getAnonymous());
        validateFillStatusFilter(anonymous, pageReqVO);

        // 2. 查询；员工按昵称搜索时先查出用户编号
        List<Long> userIds = getUserIdsByKeyword(pageReqVO);
        if (userIds != null && userIds.isEmpty()) {
            return PageResult.empty();
        }
        // 自动登记的对象都提交过，匿名问卷列出它们等于公布谁填过
        Integer source = anonymous ? SurveyRespondentSourceEnum.ASSIGNED.getSource() : null;
        PageResult<SurveyRespondentDO> pageResult = selectRespondentPage(pageReqVO, source, userIds);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }

        // 3. 拼接填写状态、员工与部门；匿名问卷不查询草稿
        Set<Long> draftIds = anonymous ? Collections.emptySet()
                : getDraftRespondentIds(pageReqVO.getSurveyId(), pageResult.getList());
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(
                convertSet(pageResult.getList(), SurveyRespondentDO::getUserId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(
                convertSet(userMap.values(), AdminUserRespDTO::getDeptId));
        return convertPage(pageResult, respondent -> {
            SurveyRespondentRespVO respVO = BeanUtils.toBean(respondent, SurveyRespondentRespVO.class)
                    .setExtKeyMask(SurveyRespondentUtils.maskExtKey(respondent.getExtKey()));
            if (anonymous) {
                respVO.setSubmitCount(null).setVisitedTime(null).setLastSubmitTime(null);
            } else {
                respVO.setFillStatus(getFillStatus(respondent, draftIds));
            }
            MapUtils.findAndThen(userMap, respondent.getUserId(), user -> {
                respVO.setNickname(user.getNickname());
                MapUtils.findAndThen(deptMap, user.getDeptId(), dept -> respVO.setDeptName(dept.getName()));
            });
            return respVO;
        });
    }

    /**
     * 校验名单的对象类型；微信用户不属于名单，且凭证包含 openid，不允许查询与导出
     */
    @VisibleForTesting
    static void validateRespondentType(Integer type) {
        if (SurveyRespondentTypeEnum.WECHAT.getType().equals(type)) {
            throw exception(RESPONDENT_TYPE_NOT_SUPPORTED);
        }
    }

    /**
     * 校验填写状态的筛选条件；匿名问卷不支持，否则可以推断谁填过
     */
    @VisibleForTesting
    static void validateFillStatusFilter(boolean anonymous, SurveyRespondentPageReqVO reqVO) {
        if (anonymous && (reqVO.getFilled() != null || reqVO.getFillStatus() != null)) {
            throw exception(RESPONDENT_ANONYMOUS_NOT_ALLOWED, "按填写状态筛选");
        }
    }

    /**
     * 查询填报对象分页
     */
    private PageResult<SurveyRespondentDO> selectRespondentPage(SurveyRespondentPageReqVO pageReqVO, Integer source,
                                                                List<Long> userIds) {
        // 情况一：不需要区分是否暂存，由数据库分页
        Integer fillStatus = pageReqVO.getFillStatus();
        if (fillStatus == null || SurveyRespondentFillStatusEnum.FILLED.getStatus().equals(fillStatus)) {
            return respondentMapper.selectPage(pageReqVO, source, userIds);
        }
        // 情况二：未填写、暂存中、已访问；草稿只保存在 Redis，先查出全部未提交的对象，按草稿过滤后再分页，保证总数正确
        List<SurveyRespondentDO> respondents = respondentMapper.selectList(pageReqVO, source, userIds);
        Set<Long> draftIds = getDraftRespondentIds(pageReqVO.getSurveyId(), respondents);
        return PageUtils.buildPageResult(pageReqVO, filterList(respondents,
                respondent -> fillStatus.equals(getFillStatus(respondent, draftIds))));
    }

    /**
     * 获得存在云端暂存草稿的填报对象编号；提交过的对象不需要区分是否暂存，不查询草稿
     */
    private Set<Long> getDraftRespondentIds(Long surveyId, List<SurveyRespondentDO> respondents) {
        Map<String, Long> identityMap = convertMap(filterList(respondents, respondent -> respondent.getSubmitCount() == 0),
                respondent -> SurveyAnswerDraftRedisDAO.buildIdentity(respondent.getUserId(), respondent),
                SurveyRespondentDO::getId);
        if (CollUtil.isEmpty(identityMap)) {
            return Collections.emptySet();
        }
        return convertSet(answerDraftRedisDAO.getExistsIdentities(surveyId, identityMap.keySet()), identityMap::get);
    }

    /**
     * 获得填报对象的填写状态
     *
     * @param draftIds 存在云端暂存草稿的填报对象编号
     */
    private static Integer getFillStatus(SurveyRespondentDO respondent, Set<Long> draftIds) {
        if (respondent.getSubmitCount() > 0) {
            return SurveyRespondentFillStatusEnum.FILLED.getStatus();
        }
        if (draftIds.contains(respondent.getId())) {
            return SurveyRespondentFillStatusEnum.DRAFT.getStatus();
        }
        return respondent.getVisitedTime() != null ? SurveyRespondentFillStatusEnum.VISITED.getStatus()
                : SurveyRespondentFillStatusEnum.UNFILLED.getStatus();
    }

    /**
     * 内部名单按昵称搜索时，查询匹配的员工编号
     *
     * @return 员工编号列表；无需按员工筛选时返回 null
     */
    private List<Long> getUserIdsByKeyword(SurveyRespondentPageReqVO reqVO) {
        if (!SurveyRespondentTypeEnum.INTERNAL.getType().equals(reqVO.getType()) || StrUtil.isBlank(reqVO.getKeyword())) {
            return null;
        }
        return convertList(adminUserApi.getUserListByNickname(reqVO.getKeyword()), AdminUserRespDTO::getId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer createUserRespondentList(SurveyRespondentCreateUserListReqVO createReqVO, Long userId) {
        // 1. 展开为在职员工
        permissionService.validateSurveyWritable(createReqVO.getSurveyId(), userId);
        Set<Long> userIds = getEnabledUserIds(createReqVO);
        if (CollUtil.isEmpty(userIds)) {
            return 0;
        }

        // 2.1 未登记的新增；按问卷查出全部员工后再比对，避免员工较多时 IN 条件过长
        Long surveyId = createReqVO.getSurveyId();
        Map<Long, SurveyRespondentDO> respondentMap = convertMap(respondentMapper.selectListBySurveyIdAndType(
                surveyId, SurveyRespondentTypeEnum.INTERNAL.getType(), null), SurveyRespondentDO::getUserId);
        List<SurveyRespondentDO> createRespondents = convertList(userIds,
                id -> new SurveyRespondentDO().setSurveyId(surveyId).setUserId(id).setSubmitCount(0)
                        .setType(SurveyRespondentTypeEnum.INTERNAL.getType())
                        .setSource(SurveyRespondentSourceEnum.ASSIGNED.getSource()),
                id -> !respondentMap.containsKey(id));
        if (CollUtil.isNotEmpty(createRespondents)) {
            respondentMapper.insertBatch(createRespondents);
        }
        // 2.2 自动登记的升级为管理员指定，并保留已提交次数
        List<SurveyRespondentDO> updateRespondents = convertList(respondentMap.values(),
                respondent -> new SurveyRespondentDO().setId(respondent.getId())
                        .setSource(SurveyRespondentSourceEnum.ASSIGNED.getSource()),
                respondent -> userIds.contains(respondent.getUserId())
                        && SurveyRespondentSourceEnum.AUTO.getSource().equals(respondent.getSource()));
        if (CollUtil.isNotEmpty(updateRespondents)) {
            respondentMapper.updateBatch(updateRespondents);
        }
        return createRespondents.size() + updateRespondents.size();
    }

    /**
     * 获得所选用户、部门（含下级）、岗位与角色下，已启用的用户编号
     */
    private Set<Long> getEnabledUserIds(SurveyRespondentCreateUserListReqVO createReqVO) {
        // 1. 用户与角色；角色只能查到用户编号，合并后一次查询
        Set<Long> userIds = new HashSet<>(CollUtil.emptyIfNull(createReqVO.getUserIds()));
        if (CollUtil.isNotEmpty(createReqVO.getRoleIds())) {
            userIds.addAll(permissionApi.getUserRoleIdListByRoleIds(createReqVO.getRoleIds()));
        }
        List<AdminUserRespDTO> users = new ArrayList<>();
        if (CollUtil.isNotEmpty(userIds)) {
            users.addAll(adminUserApi.getUserList(userIds));
        }
        // 2. 部门与岗位
        if (CollUtil.isNotEmpty(createReqVO.getDeptIds())) {
            Set<Long> deptIds = new HashSet<>(createReqVO.getDeptIds());
            deptIds.addAll(convertSet(deptApi.getChildDeptList(createReqVO.getDeptIds()), DeptRespDTO::getId));
            users.addAll(adminUserApi.getUserListByDeptIds(deptIds));
        }
        if (CollUtil.isNotEmpty(createReqVO.getPostIds())) {
            users.addAll(adminUserApi.getUserListByPostIds(createReqVO.getPostIds()));
        }
        // 3. 去重，并过滤已停用的
        return convertLinkedSet(users, AdminUserRespDTO::getId, SurveyRespondentServiceImpl::isEnabled);
    }

    /**
     * 判断用户是否启用
     */
    private static boolean isEnabled(AdminUserRespDTO user) {
        return CommonStatusEnum.ENABLE.getStatus().equals(user.getStatus());
    }

    @Override
    public Long createExternalRespondent(SurveyRespondentExternalSaveReqVO createReqVO, Long userId) {
        SurveyDO survey = permissionService.validateSurveyWritable(createReqVO.getSurveyId(), userId);
        SurveyRespondentDO respondent = SurveyRespondentUtils.buildExternalRespondent(survey.getId(), createReqVO);
        // 1. 查询凭证是否已存在
        SurveyRespondentDO dbRespondent = respondentMapper.selectBySurveyIdAndExtKey(
                survey.getId(), respondent.getExtKey());

        // 2.1 不存在，新增
        if (dbRespondent == null) {
            respondentMapper.insert(respondent);
            return respondent.getId();
        }
        // 2.2 已在名单中，不允许重复
        if (ObjUtil.notEqual(dbRespondent.getSource(), SurveyRespondentSourceEnum.AUTO.getSource())) {
            throw exception(RESPONDENT_KEY_DUPLICATE, respondent.getExtKey());
        }
        // 2.3 填报时自动登记的对象不算重复，升级为管理员指定并保留已提交次数
        respondentMapper.updateExternalById(respondent.setId(dbRespondent.getId()));
        return dbRespondent.getId();
    }

    @Override
    public void updateExternalRespondent(SurveyRespondentExternalSaveReqVO updateReqVO, Long userId) {
        // 1.1 校验权限
        SurveyDO survey = permissionService.validateSurveyWritable(updateReqVO.getSurveyId(), userId);
        boolean anonymous = Boolean.TRUE.equals(survey.getAnonymous());
        // 1.2 匿名问卷不能修改凭证，否则可通过是否重复推断谁填过；在查询对象之前拒绝，结果与对象、凭证内容无关
        boolean extKeyPresent = StrUtil.isNotBlank(updateReqVO.getExtKey());
        if (anonymous && extKeyPresent) {
            throw exception(RESPONDENT_ANONYMOUS_NOT_ALLOWED, "修改凭证");
        }
        // 1.3 可编辑范围与名单一致，看不到的对象按不存在处理，避免暴露谁填过
        Integer source = anonymous ? SurveyRespondentSourceEnum.ASSIGNED.getSource() : null;
        SurveyRespondentDO respondent = updateReqVO.getId() != null
                ? respondentMapper.selectById(updateReqVO.getId()) : null;
        if (respondent == null || !survey.getId().equals(respondent.getSurveyId())
                || !SurveyRespondentTypeEnum.EXTERNAL.getType().equals(respondent.getType())
                || SurveyRespondentUtils.isWechatRespondent(respondent)
                || (source != null && !source.equals(respondent.getSource()))) {
            throw exception(RESPONDENT_NOT_EXISTS);
        }

        // 2. 组装；未重新填写凭证时，原值只用于通过校验，不参与更新，避免覆盖并发修改后的凭证
        if (!extKeyPresent) {
            updateReqVO.setExtKey(respondent.getExtKey());
        }
        SurveyRespondentDO updateObj = SurveyRespondentUtils.buildExternalRespondent(survey.getId(), updateReqVO)
                .setId(respondent.getId());
        if (!extKeyPresent) {
            updateObj.setExtKey(null);
        }

        // 3. 校验凭证未被占用后更新；不写来源，避免把校验后被移出名单的对象重新激活
        validateExtKeyUnique(survey.getId(), respondent.getId(), updateObj.getExtKey());
        if (respondentMapper.updateExternalByIdAndSource(updateObj, source) == 0) {
            throw exception(RESPONDENT_NOT_EXISTS);
        }
    }

    /**
     * 校验凭证没有被问卷的其它对象使用；凭证为空表示不修改
     */
    @VisibleForTesting
    void validateExtKeyUnique(Long surveyId, Long id, String extKey) {
        if (extKey == null) {
            return;
        }
        SurveyRespondentDO respondent = respondentMapper.selectBySurveyIdAndExtKey(surveyId, extKey);
        if (respondent != null && ObjUtil.notEqual(respondent.getId(), id)) {
            throw exception(RESPONDENT_KEY_DUPLICATE, extKey);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteRespondentList(Long surveyId, Collection<Long> ids, Long userId) {
        // 1. 校验权限；微信用户不属于名单，忽略
        permissionService.validateSurveyWritable(surveyId, userId);
        List<Long> respondentIds = CollUtil.isEmpty(ids) ? Collections.emptyList()
                : convertList(respondentMapper.selectByIds(ids), SurveyRespondentDO::getId,
                respondent -> !SurveyRespondentUtils.isWechatRespondent(respondent));
        if (CollUtil.isEmpty(respondentIds)) {
            return;
        }
        // 2. 删除没有答卷引用的；答卷作废后提交次数会归零，但恢复时仍要按原对象校验限次，因此不能只看提交次数
        Set<Long> usedIds = answerQueryService.getAnsweredRespondentIds(surveyId, respondentIds);
        List<Long> deleteIds = filterList(respondentIds, id -> !usedIds.contains(id));
        if (CollUtil.isNotEmpty(deleteIds)) {
            respondentMapper.deleteListBySurveyIdAndIdsAndSubmitCountZero(surveyId, deleteIds);
        }

        // 3. 剩下的都是提交过的，保留记录并降级
        respondentMapper.updateListSourceBySurveyIdAndIds(surveyId, respondentIds,
                SurveyRespondentSourceEnum.AUTO.getSource());
    }

    @Override
    public void deleteRespondentListBySurveyId(Long surveyId) {
        respondentMapper.deleteListBySurveyId(surveyId);
    }

    // ========== 导入导出 ==========

    @Override
    public SurveyRespondentSheetRespBO getImportTemplate(Long surveyId, Long userId) {
        permissionService.validateSurveyWritable(surveyId, userId);
        return new SurveyRespondentSheetRespBO(buildHeads(IMPORT_HEADS), Collections.emptyList());
    }

    /**
     * 构建单行表头
     */
    private static List<List<String>> buildHeads(List<String> heads) {
        return convertList(heads, Collections::singletonList);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyRespondentImportRespVO importRespondentList(Long surveyId, Boolean updateSupport,
                                                             MultipartFile file, Long userId) {
        // 1. 校验并读取
        permissionService.validateSurveyWritable(surveyId, userId);
        List<Map<Integer, String>> rows = readRows(file);
        if (rows.size() <= 1) {
            throw exception(RESPONDENT_IMPORT_EMPTY);
        }
        validateHeads(rows.get(0));

        // 2. 逐行解析，记录失败的行；第 1 行为表头
        SurveyRespondentImportRespVO respVO = new SurveyRespondentImportRespVO();
        List<SurveyRespondentDO> respondents = new ArrayList<>();
        Set<String> extKeys = new HashSet<>();
        for (int i = 1; i < rows.size(); i++) {
            Map<Integer, String> row = rows.get(i);
            if (row == null || row.values().stream().allMatch(StrUtil::isBlank)) {
                continue;
            }
            try {
                SurveyRespondentDO respondent = SurveyRespondentUtils.buildExternalRespondent(surveyId, parseRow(row));
                if (!extKeys.add(respondent.getExtKey())) {
                    throw exception(RESPONDENT_KEY_DUPLICATE, respondent.getExtKey());
                }
                respondents.add(respondent);
            } catch (ServiceException e) {
                respVO.getFailures().add(new SurveyRespondentImportRespVO.Failure(i + 1, e.getMessage()));
            }
        }

        // 3. 写入；按问卷查出全部外部对象后再比对，避免导入较多时 IN 条件过长
        Map<String, SurveyRespondentDO> existMap = convertMap(respondentMapper.selectListBySurveyIdAndType(
                surveyId, SurveyRespondentTypeEnum.EXTERNAL.getType(), null), SurveyRespondentDO::getExtKey);
        respondents.forEach(respondent -> saveRespondent(respondent, existMap.get(respondent.getExtKey()),
                updateSupport, respVO));
        respVO.getFailures().sort(Comparator.comparing(SurveyRespondentImportRespVO.Failure::getRow));
        return respVO;
    }

    /**
     * 读取 Excel 的全部行，包含表头与空行
     */
    private static List<Map<Integer, String>> readRows(MultipartFile file) {
        try {
            // 自行处理表头，并保留空行，失败提示的行号才能与 Excel 一致
            return FesodSheet.read(file.getInputStream()).headRowNumber(0).ignoreEmptyRow(false)
                    .sheet().doReadSync();
        } catch (Exception e) {
            log.warn("[readRows][读取导入文件失败]", e);
            throw exception(IMPORT_FILE_INVALID, "请使用下载的模板，并保存为 Excel 格式");
        }
    }

    /**
     * 校验表头与模板一致，避免列错位后把其它内容当作凭证导入
     */
    @VisibleForTesting
    static void validateHeads(Map<Integer, String> headRow) {
        for (int i = 0; i < IMPORT_HEADS.size(); i++) {
            if (!IMPORT_HEADS.get(i).equals(StrUtil.trim(headRow.get(i)))) {
                throw exception(IMPORT_FILE_INVALID, "表头与模板不一致");
            }
        }
    }

    /**
     * 解析一行填报对象
     */
    private static SurveyRespondentExternalSaveReqVO parseRow(Map<Integer, String> row) {
        if (StrUtil.length(StrUtil.trim(row.get(0))) > 128 || StrUtil.length(StrUtil.trim(row.get(2))) > 128
                || StrUtil.length(StrUtil.trim(row.get(1))) > 50) {
            throw exception(RESPONDENT_KEY_INVALID, "凭证、邮箱不能超过 128 个字符，姓名不能超过 50 个字符");
        }
        return new SurveyRespondentExternalSaveReqVO().setExtKey(row.get(0)).setExtName(row.get(1))
                .setExtEmail(row.get(2));
    }

    /**
     * 写入一行；无论哪种策略都不重置已提交次数
     */
    private void saveRespondent(SurveyRespondentDO respondent, SurveyRespondentDO exist, Boolean updateSupport,
                                SurveyRespondentImportRespVO respVO) {
        if (exist == null) {
            respondentMapper.insert(respondent);
            respVO.setCreateCount(respVO.getCreateCount() + 1);
            return;
        }
        // 自动登记或已被移出名单的不算已存在，导入后获得填报资格
        if (SurveyRespondentSourceEnum.AUTO.getSource().equals(exist.getSource())) {
            respondentMapper.updateExternalById(respondent.setId(exist.getId()));
            respVO.setCreateCount(respVO.getCreateCount() + 1);
            return;
        }
        if (!Boolean.TRUE.equals(updateSupport)) {
            respVO.setSkipCount(respVO.getSkipCount() + 1);
            return;
        }
        respondentMapper.updateExternalById(respondent.setId(exist.getId()));
        respVO.setUpdateCount(respVO.getUpdateCount() + 1);
    }

    @Override
    public SurveyRespondentSheetRespBO getExportSheet(SurveyRespondentPageReqVO reqVO, Long userId) {
        SurveyDO survey = permissionService.validateSurveyWritable(reqVO.getSurveyId(), userId);
        validateRespondentType(reqVO.getType());
        boolean anonymous = Boolean.TRUE.equals(survey.getAnonymous());
        validateFillStatusFilter(anonymous, reqVO);
        boolean internal = SurveyRespondentTypeEnum.INTERNAL.getType().equals(reqVO.getType());

        // 1. 表头
        List<String> heads = new ArrayList<>(internal ? Arrays.asList("用户编号", "姓名", "部门")
                : Arrays.asList("凭证", "姓名", "邮箱"));
        if (!anonymous) {
            heads.addAll(Arrays.asList("已提交次数", "最后提交时间"));
        }

        // 2. 数据
        List<SurveyRespondentDO> respondents = getExportRespondentList(reqVO, anonymous);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(
                convertSet(respondents, SurveyRespondentDO::getUserId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(userMap.values(), AdminUserRespDTO::getDeptId));
        List<List<Object>> rows = convertList(respondents, respondent -> {
            List<Object> row = new ArrayList<>();
            if (internal) {
                AdminUserRespDTO user = userMap.get(respondent.getUserId());
                DeptRespDTO dept = user != null ? deptMap.get(user.getDeptId()) : null;
                row.addAll(Arrays.asList(String.valueOf(respondent.getUserId()), user != null ? user.getNickname() : "",
                        dept != null ? dept.getName() : ""));
            } else {
                row.addAll(Arrays.asList(respondent.getExtKey(), StrUtil.nullToEmpty(respondent.getExtName()),
                        StrUtil.nullToEmpty(respondent.getExtEmail())));
            }
            if (!anonymous) {
                row.add(respondent.getSubmitCount());
                row.add(respondent.getLastSubmitTime() != null
                        ? respondent.getLastSubmitTime().format(NORM_DATETIME_FORMATTER) : "");
            }
            return row;
        });
        return new SurveyRespondentSheetRespBO(buildHeads(heads), rows);
    }

    /**
     * 查询要导出的填报对象列表
     */
    private List<SurveyRespondentDO> getExportRespondentList(SurveyRespondentPageReqVO reqVO, boolean anonymous) {
        List<Long> userIds = getUserIdsByKeyword(reqVO);
        if (userIds != null && userIds.isEmpty()) {
            return Collections.emptyList();
        }
        // 自动登记的对象都提交过，匿名问卷导出它们等于公布谁填过
        Integer source = anonymous ? SurveyRespondentSourceEnum.ASSIGNED.getSource() : null;
        reqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        return selectRespondentPage(reqVO, source, userIds).getList();
    }

    // ========== 填报 ==========

    @Override
    public SurveyRespondentDO getRespondentByUserId(Long surveyId, Long userId) {
        return respondentMapper.selectBySurveyIdAndUserId(surveyId, userId);
    }

    @Override
    public SurveyRespondentDO validateUserRespondent(SurveyDO survey, Long userId) {
        SurveyRespondentDO respondent = getRespondentByUserId(survey.getId(), userId);
        if (SurveyRespondentScopeEnum.SPECIFIED.getScope().equals(survey.getRespondentScope()) && (respondent == null
                || !SurveyRespondentSourceEnum.ASSIGNED.getSource().equals(respondent.getSource()))) {
            throw exception(INTERNAL_NOT_RESPONDENT);
        }
        return respondent;
    }

    @Override
    public SurveyRespondentDO getRespondentByExtKey(Long surveyId, String extKey) {
        return StrUtil.isEmpty(extKey) ? null : respondentMapper.selectBySurveyIdAndExtKey(surveyId, extKey);
    }

    @Override
    public SurveyRespondentDO ensureRespondentExists(SurveyDO survey, Long userId) {
        SurveyRespondentDO respondent = getRespondentByUserId(survey.getId(), userId);
        if (respondent != null) {
            return respondent;
        }
        // 不存在，自动登记
        SurveyRespondentDO newRespondent = new SurveyRespondentDO().setSurveyId(survey.getId())
                .setType(SurveyRespondentTypeEnum.INTERNAL.getType())
                .setSource(SurveyRespondentSourceEnum.AUTO.getSource()).setUserId(userId).setSubmitCount(0);
        respondentMapper.insert(newRespondent);
        return newRespondent;
    }

    @Override
    public Long saveWechatRespondent(Long surveyId, String openid, String nickname) {
        SurveyRespondentDO respondent = SurveyRespondentUtils.buildWechatRespondent(surveyId, openid, nickname);
        SurveyRespondentDO dbRespondent = respondentMapper.selectBySurveyIdAndExtKey(surveyId, respondent.getExtKey());
        // 情况一：首次填写，登记
        if (dbRespondent == null) {
            respondentMapper.insert(respondent);
            return respondent.getId();
        }
        // 情况二：已登记，只在变化时更新；没有获取到昵称时保留原值，历史数据的类型由外部白名单修正为微信用户
        boolean nameChanged = respondent.getExtName() != null
                && ObjUtil.notEqual(respondent.getExtName(), dbRespondent.getExtName());
        if (nameChanged || ObjUtil.notEqual(respondent.getType(), dbRespondent.getType())) {
            respondentMapper.updateById(new SurveyRespondentDO().setId(dbRespondent.getId())
                    .setType(respondent.getType()).setExtName(respondent.getExtName()));
        }
        return dbRespondent.getId();
    }

    @Override
    public Map<Long, String> getRespondentDisplayNameMap(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        return convertMap(filterList(respondentMapper.selectByIds(ids),
                respondent -> StrUtil.isNotEmpty(SurveyRespondentUtils.getDisplayName(respondent))),
                SurveyRespondentDO::getId, SurveyRespondentUtils::getDisplayName);
    }

    @Override
    public Map<Long, String> getWechatOpenidMap(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        return convertMap(filterList(respondentMapper.selectByIds(ids), respondent -> StrUtil.isNotEmpty(
                        respondent.getExtKey()) && SurveyRespondentUtils.isWechatRespondent(respondent)),
                SurveyRespondentDO::getId, respondent -> StrUtil.removePrefix(
                        respondent.getExtKey(), SurveyRespondentUtils.WECHAT_KEY_PREFIX));
    }

    @Override
    public Long getAssignedRespondentCount(Long surveyId, Integer respondentType) {
        return respondentMapper.selectCountBySurveyIdAndType(surveyId, respondentType,
                SurveyRespondentSourceEnum.ASSIGNED.getSource(), false);
    }

    @Override
    public Long getFilledRespondentCount(Long surveyId, Integer respondentType) {
        return respondentMapper.selectCountBySurveyIdAndType(surveyId, respondentType,
                SurveyRespondentSourceEnum.ASSIGNED.getSource(), true);
    }

    @Override
    public void updateRespondentVisited(SurveyDO survey, SurveyRespondentDO respondent) {
        // 匿名问卷不能记录访问时间，避免与答卷的提交时间比对出填写人
        if (respondent == null || respondent.getVisitedTime() != null || Boolean.TRUE.equals(survey.getAnonymous())) {
            return;
        }
        respondentMapper.updateVisitedTimeById(respondent.getId(), LocalDateTime.now());
    }

    @Override
    public void increaseSubmitCount(SurveyDO survey, Long respondentId, LocalDateTime submitTime) {
        // 1. 条件更新；影响 0 行说明对象已移除，或超出限次
        Integer source = SurveyRespondentUtils.getAssignedRespondentType(survey) != null
                ? SurveyRespondentSourceEnum.ASSIGNED.getSource() : null;
        if (respondentMapper.updateSubmitCountIncr(
                respondentId, source, survey.getPerRespondentLimit(), submitTime) > 0) {
            return;
        }

        // 2. 区分失败的原因
        SurveyRespondentDO respondent = respondentMapper.selectById(respondentId);
        if (respondent == null || (source != null && !source.equals(respondent.getSource()))) {
            throw exception(INTERNAL_NOT_RESPONDENT);
        }
        throw exception(SHARE_LIMIT_EXCEEDED);
    }

    @Override
    public Long increaseSubmitCountForRestore(SurveyDO survey, Long respondentId, Long userId) {
        // 1. 原对象仍在
        Integer limit = survey.getPerRespondentLimit();
        if (respondentMapper.updateSubmitCountForRestore(respondentId, limit) > 0) {
            return respondentId;
        }
        if (respondentMapper.selectById(respondentId) != null) {
            throw exception(RESPONDENT_RESTORE_LIMIT_EXCEEDED);
        }

        // 2. 原对象已移除，关联到同一员工的新对象
        SurveyRespondentDO respondent = userId != null
                ? respondentMapper.selectBySurveyIdAndUserId(survey.getId(), userId) : null;
        if (respondent == null) {
            throw exception(RESPONDENT_NOT_EXISTS);
        }
        if (respondentMapper.updateSubmitCountForRestore(respondent.getId(), limit) == 0) {
            throw exception(RESPONDENT_RESTORE_LIMIT_EXCEEDED);
        }
        return respondent.getId();
    }

    @Override
    public void decreaseSubmitCount(Long respondentId) {
        respondentMapper.updateSubmitCountDecr(respondentId);
    }

    // ========== 邀请与催填 ==========

    @Override
    public SurveyMailSubmitRespVO sendMailInvite(SurveyMailInviteSendReqVO sendReqVO, Long userId) {
        // 1. 校验
        SurveyDO survey = permissionService.validateSurveyWritable(sendReqVO.getSurveyId(), userId);
        validateCollecting(survey);

        // 2. 组装收件人；没有邮箱的跳过
        List<SurveyMailSendReqBO> allMails = buildMailList(survey, sendReqVO);
        List<SurveyMailSendReqBO> mails = filterList(allMails, mail -> StrUtil.isNotBlank(mail.getMail()));
        if (CollUtil.isEmpty(mails)) {
            throw exception(MAIL_INVITE_EMPTY);
        }

        // 3. 异步发送
        getSelf().sendInviteMailListAsync(survey.getId(), getMessageTitle(survey), mails);
        return new SurveyMailSubmitRespVO(mails.size(), allMails.size() - mails.size());
    }

    /**
     * 按发送范围构建收件人列表
     */
    private List<SurveyMailSendReqBO> buildMailList(SurveyDO survey, SurveyMailInviteSendReqVO sendReqVO) {
        boolean internal = isInternal(survey);
        boolean whitelist = SurveyAccessModeEnum.WHITELIST.getMode().equals(survey.getAccessMode());
        // 情况一：内部未填的员工
        if (SurveyMailInviteSendReqVO.RANGE_INTERNAL_UNFILLED.equals(sendReqVO.getRange())) {
            String url = SurveyUrlUtils.buildFillUrl(webProperties.getAdminUi().getUrl(), survey.getId());
            return !internal ? Collections.emptyList() : convertList(getUnfilledUser(survey).getUsers(),
                    user -> new SurveyMailSendReqBO().setMail(user.getEmail()).setName(user.getNickname()).setUrl(url));
        }
        // 情况二：白名单未填的对象
        if (SurveyMailInviteSendReqVO.RANGE_WHITELIST_UNFILLED.equals(sendReqVO.getRange())) {
            return !whitelist ? Collections.emptyList() : convertList(
                    getUnfilledExternalRespondentList(survey.getId()),
                    respondent -> buildRespondentMail(survey, respondent));
        }
        // 情况三：手工填写的邮箱；内部员工问卷需登录后填写，手工邮箱无法对应到员工
        if (internal) {
            throw exception(MAIL_INVITE_INTERNAL_MANUAL);
        }
        Set<String> manualMails = validateManualMails(sendReqVO.getMails());
        if (whitelist) {
            return buildWhitelistManualMailList(survey, manualMails);
        }
        String url = SurveyUrlUtils.buildShareUrl(webProperties.getAdminUi().getUrl(), survey.getCode(), null);
        return convertList(manualMails, mail -> new SurveyMailSendReqBO().setMail(mail).setUrl(url));
    }

    /**
     * 构建白名单问卷的手工邮件：只能发给管理员指定且未填写的名单邮箱，并使用各自的填报地址
     */
    private List<SurveyMailSendReqBO> buildWhitelistManualMailList(SurveyDO survey, Set<String> manualMails) {
        // 逐个邮箱校验会暴露谁填写过，匿名问卷只能按名单统一发送
        if (Boolean.TRUE.equals(survey.getAnonymous())) {
            throw exception(RESPONDENT_ANONYMOUS_NOT_ALLOWED, "手工填写邮箱");
        }
        List<SurveyRespondentDO> respondents = filterList(getUnfilledExternalRespondentList(survey.getId()),
                respondent -> manualMails.contains(normalizeMail(respondent.getExtEmail())));
        Set<String> respondentMails = convertSet(respondents, respondent -> normalizeMail(respondent.getExtEmail()));
        for (String mail : manualMails) {
            if (!respondentMails.contains(mail)) {
                throw exception(MAIL_INVITE_NOT_IN_LIST, mail);
            }
        }
        return convertList(respondents, respondent -> buildRespondentMail(survey, respondent));
    }

    /**
     * 构建名单对象的邮件；地址带上本人的凭证，打开后无需再填写
     */
    private SurveyMailSendReqBO buildRespondentMail(SurveyDO survey, SurveyRespondentDO respondent) {
        return new SurveyMailSendReqBO().setMail(respondent.getExtEmail()).setName(respondent.getExtName())
                .setUrl(SurveyUrlUtils.buildShareUrl(webProperties.getAdminUi().getUrl(),
                        survey.getCode(), respondent.getExtKey()));
    }

    /**
     * 统一邮箱的空白与大小写，用于去重和比对名单
     */
    private static String normalizeMail(String mail) {
        return StrUtil.nullToEmpty(mail).trim().toLowerCase();
    }

    /**
     * 校验手工填写的邮箱，并规范化与去重
     */
    @VisibleForTesting
    static Set<String> validateManualMails(List<String> mails) {
        Set<String> result = convertLinkedSet(mails, SurveyRespondentServiceImpl::normalizeMail, StrUtil::isNotBlank);
        for (String mail : result) {
            if (!SurveyFormatUtils.isEmail(mail)) {
                throw exception(MAIL_INVITE_ADDRESS_INVALID, mail);
            }
        }
        return result;
    }

    /**
     * 异步逐封发送邀请邮件，一封失败不影响其它
     */
    @Async
    public void sendInviteMailListAsync(Long surveyId, String title, List<SurveyMailSendReqBO> mails) {
        for (SurveyMailSendReqBO mail : mails) {
            try {
                mailSendApi.sendSingleMailToAdmin(new MailSendSingleToUserReqDTO()
                        .setToMails(Collections.singletonList(mail.getMail()))
                        .setTemplateCode(MessageTemplateConstants.MAIL_INVITE)
                        .setTemplateParams(MapUtil.<String, Object>builder("title", title)
                                .put("name", StrUtil.blankToDefault(mail.getName(), DEFAULT_NAME))
                                .put("url", mail.getUrl()).build()));
            } catch (Exception e) {
                log.error("[sendInviteMailListAsync][问卷({}) 发送邀请邮件失败]", surveyId, e);
            }
        }
    }

    @Override
    public SurveyRespondentUnfilledCountRespVO getUnfilledCount(Long surveyId, Long userId) {
        SurveyDO survey = permissionService.validateSurveyWritable(surveyId, userId);
        SurveyUnfilledUserRespBO unfilled = isInternal(survey) ? getUnfilledUser(survey)
                : new SurveyUnfilledUserRespBO(0, Collections.emptyList());
        int unfilledCount = unfilled.getUsers().size();
        return new SurveyRespondentUnfilledCountRespVO().setRespondentCount(unfilled.getRespondentCount())
                .setFilledCount(unfilled.getRespondentCount() - unfilledCount).setUnfilledCount(unfilledCount)
                .setNoMailCount(filterList(unfilled.getUsers(), user -> StrUtil.isBlank(user.getEmail())).size())
                .setAnonymous(survey.getAnonymous());
    }

    @Override
    public SurveyMailSubmitRespVO remindUnfilled(SurveyRespondentRemindReqVO reqVO, Long userId) {
        // 1.1 校验
        Long surveyId = reqVO.getSurveyId();
        SurveyDO survey = permissionService.validateSurveyWritable(surveyId, userId);
        validateCollecting(survey);
        // 1.2 获得要催填的员工；只选邮件时，没有邮箱的员工跳过
        boolean notify = reqVO.getChannels().contains(CHANNEL_NOTIFY);
        boolean mail = reqVO.getChannels().contains(CHANNEL_MAIL);
        List<AdminUserRespDTO> users = isInternal(survey) ? getUnfilledUser(survey).getUsers()
                : Collections.emptyList();
        List<AdminUserRespDTO> remindUsers = filterList(users, user -> notify || StrUtil.isNotBlank(user.getEmail()));
        if (CollUtil.isEmpty(remindUsers)) {
            throw exception(RESPONDENT_REMIND_EMPTY);
        }

        // 2. 异步发送
        getSelf().sendRemindListAsync(survey, getMessageTitle(survey), remindUsers, notify, mail);
        return new SurveyMailSubmitRespVO(remindUsers.size(), users.size() - remindUsers.size());
    }

    /**
     * 异步逐人催填，一人失败不影响其它人
     */
    @Async
    public void sendRemindListAsync(SurveyDO survey, String title, List<AdminUserRespDTO> users,
                                    boolean notify, boolean mail) {
        String endTime = survey.getEndTime() != null
                ? survey.getEndTime().format(NORM_DATETIME_MINUTE_FORMATTER) : NO_END_TIME;
        String url = SurveyUrlUtils.buildFillUrl(webProperties.getAdminUi().getUrl(), survey.getId());
        for (AdminUserRespDTO user : users) {
            if (notify) {
                sendQuietly(survey.getId(), user.getId(), () -> notifyMessageSendApi.sendSingleMessageToAdmin(
                        new NotifySendSingleToUserReqDTO().setUserId(user.getId())
                                .setTemplateCode(MessageTemplateConstants.NOTIFY_REMIND)
                                .setTemplateParams(MapUtil.<String, Object>builder("title", title)
                                        .put("endTime", endTime).build())));
            }
            if (mail && StrUtil.isNotBlank(user.getEmail())) {
                sendQuietly(survey.getId(), user.getId(), () -> mailSendApi.sendSingleMailToAdmin(
                        new MailSendSingleToUserReqDTO().setUserId(user.getId())
                                .setTemplateCode(MessageTemplateConstants.MAIL_REMIND)
                                .setTemplateParams(MapUtil.<String, Object>builder("title", title)
                                        .put("name", user.getNickname()).put("endTime", endTime).put("url", url).build())));
            }
        }
    }

    /**
     * 执行一次发送，失败时只记录日志
     */
    private static void sendQuietly(Long surveyId, Long userId, Runnable sender) {
        try {
            sender.run();
        } catch (Exception e) {
            log.error("[sendQuietly][问卷({}) 用户({}) 催填失败]", surveyId, userId, e);
        }
    }

    /**
     * 获得内部问卷应填与未填的在职员工
     */
    @VisibleForTesting
    SurveyUnfilledUserRespBO getUnfilledUser(SurveyDO survey) {
        // 1. 应填员工：全员可填时为全部在职员工，否则为名单中的在职员工
        List<SurveyRespondentDO> respondents = respondentMapper.selectListBySurveyIdAndType(survey.getId(),
                SurveyRespondentTypeEnum.INTERNAL.getType(), null);
        List<AdminUserRespDTO> users;
        if (SurveyRespondentScopeEnum.ALL.getScope().equals(survey.getRespondentScope())) {
            users = adminUserApi.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus());
        } else {
            Set<Long> userIds = convertSet(respondents, SurveyRespondentDO::getUserId,
                    respondent -> SurveyRespondentSourceEnum.ASSIGNED.getSource().equals(respondent.getSource()));
            users = CollUtil.isEmpty(userIds) ? Collections.emptyList()
                    : filterList(adminUserApi.getUserList(userIds), SurveyRespondentServiceImpl::isEnabled);
        }

        // 2. 去掉已填的
        Set<Long> filledUserIds = convertSet(respondents, SurveyRespondentDO::getUserId,
                respondent -> respondent.getSubmitCount() > 0);
        return new SurveyUnfilledUserRespBO(users.size(), filterList(users, user -> !filledUserIds.contains(user.getId())));
    }

    /**
     * 获得白名单中尚未提交的对象
     */
    @VisibleForTesting
    List<SurveyRespondentDO> getUnfilledExternalRespondentList(Long surveyId) {
        return filterList(respondentMapper.selectListBySurveyIdAndType(surveyId,
                SurveyRespondentTypeEnum.EXTERNAL.getType(), SurveyRespondentSourceEnum.ASSIGNED.getSource()),
                respondent -> respondent.getSubmitCount() == 0);
    }

    /**
     * 校验问卷可以填写；未发布、已暂停、未开始、已截止或已满时，收件人打开后也无法填写
     */
    @VisibleForTesting
    void validateCollecting(SurveyDO survey) {
        if (survey.getVersion() == null) {
            throw exception(SURVEY_NOT_PUBLISHED);
        }
        if (!SurveyStatusEnum.COLLECTING.getStatus().equals(survey.getStatus())) {
            throw exception(SURVEY_STATUS_ERROR);
        }
        answerQueryService.validateShareOpen(survey);
    }

    /**
     * 判断是否为内部填写的问卷
     */
    private static boolean isInternal(SurveyDO survey) {
        return SurveyAccessModeEnum.PRIVATE.getMode().equals(survey.getAccessMode());
    }

    /**
     * 获得消息中展示的问卷标题，过长时截断
     */
    private String getMessageTitle(SurveyDO survey) {
        return SurveyContentUtils.truncateMessageTitle(versionService.getPublishedTitle(survey));
    }

    /**
     * 获得自身的代理对象，解决 @Async 在类内调用时不生效的问题
     *
     * @return 自己
     */
    private SurveyRespondentServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}

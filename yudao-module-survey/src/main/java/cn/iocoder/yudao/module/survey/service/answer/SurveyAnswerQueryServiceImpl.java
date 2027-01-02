package cn.iocoder.yudao.module.survey.service.answer;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.collection.ListUtil;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.date.DateUtil;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.lang.func.VoidFunc1;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.excel.core.handler.ColumnWidthMatchStyleStrategy;
import cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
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
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyAnswerDraftRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyIpLimitRedisDAO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerFilterLogicEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyDraftSourceEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveySystemKeyEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyCollectStateEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationLevel;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyRandomDrawUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerFilterReqBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerQueryReqBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyCollectStateRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyExportFileRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import cn.iocoder.yudao.module.survey.service.ocr.SurveyOcrService;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionSourceService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyRespondentService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerExportUtils;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerUtils;
import cn.iocoder.yudao.module.survey.util.SurveyClientInfoUtils;
import cn.iocoder.yudao.module.survey.util.SurveyItemUtils;
import cn.iocoder.yudao.module.survey.util.SurveyPrivacyUtils;
import cn.iocoder.yudao.module.survey.util.SurveyQuestionUtils;
import cn.iocoder.yudao.module.survey.util.SurveyRespondentUtils;
import cn.iocoder.yudao.module.survey.util.SurveySettingUtils;
import cn.iocoder.yudao.module.survey.util.SurveyShareQueryUtils;
import cn.iocoder.yudao.module.survey.util.SurveySpssExportUtils;
import cn.iocoder.yudao.module.survey.util.SurveyWordPrintUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.apache.fesod.sheet.ExcelWriter;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.write.metadata.WriteSheet;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;
import org.springframework.validation.annotation.Validated;

import java.io.BufferedOutputStream;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static cn.hutool.core.date.DatePattern.NORM_DATETIME_MINUTE_FORMATTER;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;

/**
 * 答卷【读】Service 实现类：答卷查询、导出，以及公开填报与内部填报共用的收集状态、表单与名额
 *
 * 管理端查询统一返回隐藏身份后的 VO，参见 {@link SurveyPrivacyUtils#hideIdentity(SurveyAnswerDO)}
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class SurveyAnswerQueryServiceImpl implements SurveyAnswerQueryService {

    /**
     * 根部门的父部门编号
     */
    private static final Long DEPT_ROOT_ID = 0L;

    @Resource
    private SurveyAnswerMapper answerMapper;

    @Resource
    private SurveyAnswerDraftRedisDAO answerDraftRedisDAO;
    @Resource
    private SurveyIpLimitRedisDAO ipLimitRedisDAO;

    @Resource
    private SurveyPermissionService permissionService;
    @Resource
    private SurveyVersionService versionService;
    @Resource
    private SurveyOptionQuotaService optionQuotaService;
    @Resource
    private SurveyOptionSourceService optionSourceService;
    @Resource
    private SurveyOcrService ocrService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private SurveyStatisticsService statisticsService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private SurveyRespondentService respondentService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;
    @Resource
    private FileApi fileApi;

    @Resource
    private SurveyProperties surveyProperties;

    // ========== 答卷查询 ==========

    @Override
    public PageResult<SurveyAnswerRespVO> getAnswerPage(SurveyAnswerPageReqVO pageReqVO, Long userId) {
        permissionService.validateSurveyReadable(pageReqVO.getSurveyId(), userId);
        // 1. 查询当前页的答卷编号，避免排序、分页时带上答案大字段
        SurveyAnswerQueryReqBO query = buildQuery(pageReqVO);
        if (query == null) {
            return PageResult.empty();
        }
        List<Long> ids;
        Long total;
        if (CollUtil.isEmpty(query.getFilters())) {
            // 1.1 没有题目条件：直接由数据库分页
            PageResult<SurveyAnswerDO> pageResult = answerMapper.selectIdPage(pageReqVO, query);
            ids = convertList(pageResult.getList(), SurveyAnswerDO::getId);
            total = pageResult.getTotal();
        } else {
            // 1.2 有题目条件：数据库只能缩小范围，精确匹配后才知道总数，因此在内存中分页
            List<Long> allIds = getFilteredAnswerIdList(query);
            ids = CollUtil.page(pageReqVO.getPageNo() - 1, pageReqVO.getPageSize(), allIds);
            total = (long) allIds.size();
        }
        if (CollUtil.isEmpty(ids)) {
            return PageResult.empty(total);
        }

        // 2. 按编号查询完整答卷
        return new PageResult<>(getAnswerList(ids), total);
    }

    @Override
    public PageResult<SurveyAnswerRecycleRespVO> getAnswerRecyclePage(SurveyAnswerRecyclePageReqVO pageReqVO, Long userId) {
        Long surveyId = pageReqVO.getSurveyId();
        permissionService.validateSurveyOwner(surveyId, userId);
        // 1. 查询当前页的答卷编号，避免排序、分页时带上答案大字段
        LocalDateTime[] endTime = ArrayUtil.isEmpty(pageReqVO.getEndTime()) ? null : buildTimeRange(
                isAnonymousSurvey(surveyId), pageReqVO.getEndTime()[0], pageReqVO.getEndTime()[1]);
        PageResult<SurveyAnswerDO> pageResult = answerMapper.selectRecycleIdPage(pageReqVO, surveyId,
                pageReqVO.getStatus(), endTime);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }

        // 2. 按编号查询完整答卷，保持分页的顺序；删除后不再更新答卷，更新时间即删除时间
        List<Long> ids = convertList(pageResult.getList(), SurveyAnswerDO::getId);
        Map<Long, SurveyAnswerDO> answerMap = convertMap(answerMapper.selectRecycleListByIds(ids), SurveyAnswerDO::getId);
        List<SurveyAnswerRecycleRespVO> list = buildAnswerList(convertList(ids, answerMap::get),
                SurveyAnswerRecycleRespVO.class);
        list.forEach(respVO -> respVO.setDeleteTime(answerMap.get(respVO.getId()).getUpdateTime()));
        return new PageResult<>(list, pageResult.getTotal());
    }

    /**
     * 按查询条件获得答卷编号列表，顺序同分页；不校验权限，由调用方负责
     *
     * @param pageReqVO 查询条件，忽略分页参数
     * @return 答卷编号列表
     */
    @VisibleForTesting
    List<Long> getAnswerIdList(SurveyAnswerPageReqVO pageReqVO) {
        SurveyAnswerQueryReqBO query = buildQuery(pageReqVO);
        if (query == null) {
            return Collections.emptyList();
        }
        if (CollUtil.isNotEmpty(query.getFilters())) {
            return getFilteredAnswerIdList(query);
        }
        return convertList(answerMapper.selectIdList(query), SurveyAnswerDO::getId);
    }

    /**
     * 组装查询条件
     *
     * @return 查询条件；带题目条件又指定了非有效状态时没有结果，返回 null
     */
    private SurveyAnswerQueryReqBO buildQuery(SurveyAnswerPageReqVO reqVO) {
        // 1. 基础条件；匿名问卷不按渠道筛选，时间按天取整，避免借筛选条件推断填写人
        boolean anonymous = isAnonymousSurvey(reqVO.getSurveyId());
        SurveyAnswerQueryReqBO query = new SurveyAnswerQueryReqBO().setSurveyId(reqVO.getSurveyId())
                .setAnonymous(anonymous).setStatus(reqVO.getStatus()).setAuditStatus(reqVO.getAuditStatus())
                .setCheckedIn(reqVO.getCheckedIn()).setCheckInCode(SurveyAnswerUtils.normalizeCheckInCode(reqVO.getCheckInCode()))
                .setChannelCode(anonymous ? null : StrUtil.emptyToNull(reqVO.getChannelCode()));
        if (ArrayUtil.isNotEmpty(reqVO.getEndTime())) {
            query.setEndTime(buildTimeRange(anonymous, reqVO.getEndTime()[0], reqVO.getEndTime()[1]));
        }
        // 2. 题目条件，只查有效答卷
        List<SurveyAnswerFilterReqBO> filters = StrUtil.isBlank(reqVO.getFilters()) ? Collections.emptyList()
                : SurveyAnswerUtils.parseFilters(reqVO.getFilters(),
                        versionService.getMergedQuestionMap(reqVO.getSurveyId()));
        if (CollUtil.isEmpty(filters)) {
            return query;
        }
        Integer validStatus = SurveyAnswerStatusEnum.VALID.getStatus();
        if (query.getStatus() != null && ObjUtil.notEqual(query.getStatus(), validStatus)) {
            return null;
        }
        return query.setStatus(validStatus).setFilters(filters).setFilterLogic(ObjUtil.defaultIfNull(
                reqVO.getFilterLogic(), SurveyAnswerFilterLogicEnum.AND.getLogic()));
    }

    /**
     * 构建提交时间、更新时间范围；匿名问卷按天取整，避免借筛选条件推断精确的提交时间
     *
     * @param beginTime 开始时间，为空时不限
     * @param endTime 结束时间，为空时不限
     */
    private static LocalDateTime[] buildTimeRange(boolean anonymous, LocalDateTime beginTime, LocalDateTime endTime) {
        return !anonymous ? new LocalDateTime[]{beginTime, endTime} : new LocalDateTime[]{
                beginTime != null ? LocalDateTimeUtil.beginOfDay(beginTime) : null,
                endTime != null ? LocalDateTimeUtil.endOfDay(endTime, true) : null};
    }

    /**
     * 分批读取数据库初筛后的答卷，在内存中精确匹配题目条件
     *
     * 初筛条件参见 {@link SurveyAnswerMapper#appendFilter(QueryWrapperX, SurveyAnswerFilterReqBO)}
     *
     * @return 符合条件的答卷编号，顺序同分页
     */
    private List<Long> getFilteredAnswerIdList(SurveyAnswerQueryReqBO query) {
        // 1. 匹配；只保留排序用到的字段，避免全部答案同时留在内存；只有按总分、维度筛选时才需要计分
        boolean needScore = anyMatch(query.getFilters(), filter -> StrUtil.equalsAny(filter.getQuestionKey(),
                SurveySystemKeyEnum.TOTAL.getKey(), SurveySystemKeyEnum.DIM.getKey()));
        List<SurveyAnswerDO> matchedAnswers = new ArrayList<>();
        Map<Integer, SurveySchema> schemaMap = new HashMap<>();
        answerMapper.forEachBatch(query, answers -> answers.forEach(answer -> {
            SurveySchema schema = schemaMap.computeIfAbsent(answer.getVersion(),
                    version -> versionService.getSchema(query.getSurveyId(), version));
            if (SurveyAnswerUtils.matchFilters(query.getFilters(), query.getFilterLogic(),
                    SurveyItemUtils.buildItemList(answer, schema, needScore))) {
                matchedAnswers.add(new SurveyAnswerDO().setId(answer.getId())
                        .setClientAnswerId(answer.getClientAnswerId()).setEndTime(answer.getEndTime()));
            }
        }));
        // 2. 排序；实名问卷已按编号倒序
        if (Boolean.TRUE.equals(query.getAnonymous())) {
            matchedAnswers.sort(Comparator.comparing((SurveyAnswerDO answer) -> answer.getEndTime().toLocalDate())
                    .thenComparing(SurveyAnswerDO::getClientAnswerId).reversed());
        }
        return convertList(matchedAnswers, SurveyAnswerDO::getId);
    }

    /**
     * 按编号获得答卷列表，顺序同 ids，不存在的忽略；不校验权限，由调用方负责
     *
     * @param ids 答卷编号列表
     * @return 答卷列表
     */
    @VisibleForTesting
    List<SurveyAnswerRespVO> getAnswerList(Collection<Long> ids) {
        return buildAnswerList(selectListInOrder(ids), SurveyAnswerRespVO.class);
    }

    /**
     * 按编号查询完整答卷，保持编号的顺序，不存在的忽略
     */
    private List<SurveyAnswerDO> selectListInOrder(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        Map<Long, SurveyAnswerDO> answerMap = convertMap(answerMapper.selectByIds(ids), SurveyAnswerDO::getId);
        return convertList(ids, answerMap::get);
    }

    @Override
    public SurveyAnswerDetailRespVO getAnswer(Long id, Long userId) {
        SurveyAnswerDO answer = answerMapper.selectById(id);
        if (answer == null) {
            return null;
        }
        permissionService.validateSurveyReadable(answer.getSurveyId(), userId);
        SurveyAnswerDO prev = answerMapper.selectPrev(answer);
        SurveyAnswerDO next = answerMapper.selectNext(answer);
        return buildDetailList(Collections.singletonList(answer)).get(0)
                .setPrevId(prev != null ? prev.getId() : null)
                .setNextId(next != null ? next.getId() : null);
    }

    @Override
    public List<SurveyAnswerDetailRespVO> getAnswerDetailList(Long surveyId, Collection<Long> ids, Long userId) {
        permissionService.validateSurveyReadable(surveyId, userId);
        return buildDetailList(filterList(selectListInOrder(new LinkedHashSet<>(ids)),
                answer -> surveyId.equals(answer.getSurveyId())));
    }

    @Override
    public List<SurveyAnswerColumnRespVO> getAnswerColumnList(Long surveyId, Long userId) {
        SurveyDO survey = permissionService.validateSurveyReadable(surveyId, userId);
        // 1. 每道题一列，矩阵按行拆成多列
        List<SurveyAnswerColumnRespVO> columns = new ArrayList<>();
        for (SurveyMergedQuestionRespBO merged : versionService.getMergedQuestionMap(surveyId).values()) {
            SurveyQuestion question = merged.getQuestion();
            String title = SurveyAnswerUtils.toSingleLineText(question.getTitle());
            int firstIndex = columns.size();
            if (CollUtil.isEmpty(question.getRows())) {
                columns.add(buildColumn(merged, title));
            } else {
                for (SurveyAxis row : question.getRows()) {
                    columns.add(buildColumn(merged, title + " - " + SurveyAnswerUtils.toSingleLineText(row.getLabel()))
                            .setRowKey(row.getKey())
                            .setRemoved(merged.getRemoved() || merged.getRemovedRowKeys().contains(row.getKey())));
                }
            }
            // 列标题用原文案，因此最后再标注已删除的选项、行与列
            SurveyQuestionUtils.markRemoved(merged);
            columns.get(firstIndex).setQuestion(question);
        }
        // 2. 是否开启测评
        boolean evaluationEnabled = isEvaluationEnabled(surveyId);
        // 3. 实名且开启微信授权时，可选导出微信 OpenID；属于敏感信息，默认不勾选
        if (!isAnonymousSurvey(surveyId) && SurveySettingUtils.isWechatAuthEnabled(survey)) {
            columns.add(new SurveyAnswerColumnRespVO().setKey(SurveyAnswerExportUtils.COLUMN_WECHAT_OPENID)
                    .setTitle(SurveyAnswerExportUtils.COLUMN_WECHAT_OPENID_TITLE).setRemoved(false).setChecked(false));
        }
        columns.forEach(column -> column.setEvaluationEnabled(evaluationEnabled));
        return columns;
    }

    /**
     * 是否有版本开启了测评
     */
    private boolean isEvaluationEnabled(Long surveyId) {
        return CollUtil.contains(versionService.getSchemaList(surveyId),
                schema -> schema.getEvaluation() != null && Boolean.TRUE.equals(schema.getEvaluation().getEnabled()));
    }

    /**
     * 构建答卷列表的题目列
     */
    private static SurveyAnswerColumnRespVO buildColumn(SurveyMergedQuestionRespBO merged, String title) {
        return new SurveyAnswerColumnRespVO().setKey(merged.getQuestion().getKey()).setTitle(title)
                .setType(merged.getQuestion().getType()).setRemoved(merged.getRemoved())
                .setVersion(merged.getVersion());
    }

    @Override
    public String getAnswerUserName(SurveyAnswerDO answer) {
        return buildAnswerList(Collections.singletonList(answer), SurveyAnswerRespVO.class).get(0).getUserName();
    }

    /**
     * 组装答卷列表；匿名答卷先隐藏身份，再拷贝与关联查询
     */
    private <T extends SurveyAnswerRespVO> List<T> buildAnswerList(List<SurveyAnswerDO> answerList, Class<T> clazz) {
        if (CollUtil.isEmpty(answerList)) {
            return Collections.emptyList();
        }
        List<SurveyAnswerDO> hiddenAnswerList = SurveyPrivacyUtils.hideIdentity(answerList);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(
                convertSet(hiddenAnswerList, SurveyAnswerDO::getUserId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(hiddenAnswerList, SurveyAnswerDO::getDeptId));
        // 匿名答卷的填报对象已隐藏，不会查出白名单姓名与微信昵称
        Map<Long, String> respondentNameMap = respondentService.getRespondentDisplayNameMap(
                convertSet(hiddenAnswerList, SurveyAnswerDO::getRespondentId, answer -> answer.getRespondentId() != null));
        Map<Long, Long> respondentIdMap = convertMap(filterList(hiddenAnswerList, answer -> answer.getRespondentId() != null),
                SurveyAnswerDO::getId, SurveyAnswerDO::getRespondentId);
        Map<Integer, SurveySchema> schemaMap = getSchemaMap(answerList);
        return BeanUtils.toBean(hiddenAnswerList, clazz, respVO -> {
            respVO.setLevelName(getLevelName(schemaMap.get(respVO.getVersion()), respVO.getTotalScore()));
            MapUtils.findAndThen(respondentNameMap, respondentIdMap.get(respVO.getId()), respVO::setUserName);
            MapUtils.findAndThen(userMap, respVO.getUserId(), user -> respVO.setUserName(user.getNickname()));
            MapUtils.findAndThen(deptMap, respVO.getDeptId(), dept -> respVO.setDeptName(dept.getName()));
            respVO.setIpRegion(SurveyClientInfoUtils.getIpRegion(respVO.getUserIp()));
            respVO.setOs(SurveyClientInfoUtils.getOsName(respVO.getUserAgent()));
            respVO.setBrowser(SurveyClientInfoUtils.getBrowserName(respVO.getUserAgent()));
        });
    }

    /**
     * 组装答卷详情：补充所属版本的内容与测评结果
     */
    private List<SurveyAnswerDetailRespVO> buildDetailList(List<SurveyAnswerDO> answerList) {
        List<SurveyAnswerDetailRespVO> details = buildAnswerList(answerList, SurveyAnswerDetailRespVO.class);
        Map<Integer, SurveySchema> schemaMap = getSchemaMap(answerList);
        optionSourceService.fillHistoryOptions(schemaMap.values());
        Map<Long, SurveyAnswerDO> answerMap = convertMap(answerList, SurveyAnswerDO::getId);
        details.forEach(detail -> {
            // 修改答卷时只能选择当前可选的选项，已选的历史选项仍然保留，因此各答卷的选项可能不同
            SurveySchema schema = schemaMap.get(detail.getVersion());
            if (SurveySchemaUtils.hasDynamicOption(schema)) {
                schema = SurveySchemaUtils.copy(schema);
                SurveySchemaUtils.retainAnswerOptions(schema, detail.getAnswers());
            }
            schema = SurveyRandomDrawUtils.buildAnswerSchema(schema, answerMap.get(detail.getId()).getDrawnQuestionKeys(),
                    Collections.singletonList(detail.getAnswers()));
            detail.setSchema(schema).setEvaluation(buildEvaluation(detail, schema));
        });
        return details;
    }

    /**
     * 组装测评结果；版本不可变，按版本规则重算即可还原最高分与各维度的等级
     */
    private static SurveyAnswerDetailRespVO.Evaluation buildEvaluation(SurveyAnswerDetailRespVO detail, SurveySchema schema) {
        SurveyScoreResult score = detail.getTotalScore() != null ? SurveyScoreEngine.score(schema,
                SurveyLogicEngine.evaluate(schema, detail.getAnswers()), detail.getAnswers()) : null;
        if (score == null) {
            return null;
        }
        return new SurveyAnswerDetailRespVO.Evaluation().setTotal(detail.getTotalScore()).setMax(score.getMax())
                .setLevelName(detail.getLevelName())
                .setDimensions(BeanUtils.toBean(score.getDimensions(), SurveyAnswerDetailRespVO.Dimension.class));
    }

    /**
     * 获得答卷所属版本的问卷内容，同一批答卷属于同一问卷
     */
    private Map<Integer, SurveySchema> getSchemaMap(List<SurveyAnswerDO> answerList) {
        return convertMap(convertSet(answerList, SurveyAnswerDO::getVersion), version -> version,
                version -> versionService.getSchema(answerList.get(0).getSurveyId(), version));
    }

    /**
     * 按总分获得等级名，区间左闭右开，上限为空表示不限
     */
    private static String getLevelName(SurveySchema schema, BigDecimal totalScore) {
        if (totalScore == null || schema.getEvaluation() == null) {
            return null;
        }
        SurveyEvaluationLevel level = CollUtil.findOne(CollUtil.emptyIfNull(schema.getEvaluation().getLevels()),
                item -> totalScore.compareTo(item.getMin()) >= 0
                        && (item.getMax() == null || totalScore.compareTo(item.getMax()) < 0));
        return level != null ? level.getName() : null;
    }

    // ========== 答卷导出 ==========

    @Override
    public SurveyExportFileRespBO exportAnswerExcel(SurveyAnswerExportReqVO reqVO, Long userId) {
        SurveyDO survey = permissionService.validateSurveyReadable(reqVO.getSurveyId(), userId);
        List<Long> answerIds = resolveExportAnswerIds(reqVO.getSurveyId(), reqVO.getIds(), reqVO);
        File file = writeTempFile(".xlsx", outputStream -> writeAnswerExcel(outputStream, survey, reqVO, answerIds));
        return new SurveyExportFileRespBO(file, SurveyAnswerExportUtils.buildFilename(survey, "答卷", ".xlsx"));
    }

    @Override
    public SurveyExportFileRespBO exportAnswerCsv(SurveyAnswerExportReqVO reqVO, Long userId) {
        SurveyDO survey = permissionService.validateSurveyReadable(reqVO.getSurveyId(), userId);
        List<Long> answerIds = resolveExportAnswerIds(reqVO.getSurveyId(), reqVO.getIds(), reqVO);
        List<SurveyAnswerExportUtils.BaseColumn> baseColumns = buildBaseColumns(survey, reqVO);
        List<SurveyAnswerExportUtils.QuestionColumn> questionColumns = buildQuestionColumns(reqVO);
        File file = writeTempFile(".csv", outputStream -> {
            Writer writer = new BufferedWriter(new OutputStreamWriter(outputStream, StandardCharsets.UTF_8));
            SurveyAnswerExportUtils.writeCsvHeads(writer, SurveyAnswerExportUtils.buildHeads(baseColumns, questionColumns));
            forEachAnswerRows(reqVO, answerIds, baseColumns, questionColumns,
                    rows -> SurveyAnswerExportUtils.writeCsvRows(writer, rows));
            writer.flush();
        });
        return new SurveyExportFileRespBO(file, SurveyAnswerExportUtils.buildFilename(survey, "答卷", ".csv"));
    }

    @Override
    public SurveyExportFileRespBO exportAnswerBundle(SurveyAnswerExportReqVO reqVO, Long userId) {
        SurveyDO survey = permissionService.validateSurveyReadable(reqVO.getSurveyId(), userId);
        // 1. 查询答卷与附件；共用一份答卷编号，保证两部分内容一致
        List<Long> answerIds = resolveExportAnswerIds(reqVO.getSurveyId(), reqVO.getIds(), reqVO);
        List<SurveyAnswerExportUtils.Attachment> attachments = getAttachmentList(
                survey.getId(), answerIds, reqVO.getAttachmentNameTemplate());

        // 2. 写入压缩包；没有附件或附件全部读取失败时，仍然保留 Excel
        String filename = SurveyAnswerExportUtils.buildFilename(survey, "答卷", ".xlsx");
        File file = writeTempFile(".zip", outputStream -> {
            try (ZipOutputStream zip = new ZipOutputStream(outputStream, StandardCharsets.UTF_8)) {
                zip.putNextEntry(new ZipEntry(filename));
                // 写 Excel 时会关闭输出流，这里避免连带关闭压缩包
                writeAnswerExcel(StreamUtils.nonClosing(zip), survey, reqVO, answerIds);
                zip.closeEntry();
                writeAttachments(zip, "附件/", attachments);
            }
        });
        return new SurveyExportFileRespBO(file, FileUtil.mainName(filename) + ".zip");
    }

    @Override
    public SurveyExportFileRespBO exportAnswerSpss(SurveyAnswerExportReqVO reqVO, Long userId) {
        Long surveyId = reqVO.getSurveyId();
        SurveyDO survey = permissionService.validateSurveyReadable(surveyId, userId);
        List<Long> answerIds = resolveExportAnswerIds(surveyId, reqVO.getIds(), reqVO);
        List<SurveyAnswerExportUtils.BaseColumn> baseColumns = buildBaseColumns(survey, reqVO);
        List<SurveySpssExportUtils.Variable> variables = SurveySpssExportUtils.buildVariables(baseColumns,
                versionService.getMergedQuestionMap(surveyId).values(), reqVO.getColumns());
        File file = writeTempFile(".zip", outputStream -> {
            try (ZipOutputStream zip = new ZipOutputStream(outputStream, StandardCharsets.UTF_8)) {
                Writer writer = new BufferedWriter(new OutputStreamWriter(zip, StandardCharsets.UTF_8));
                // 1. 边查询边写入数据，同时记录变量的宽度
                zip.putNextEntry(new ZipEntry(SurveySpssExportUtils.DATA_FILENAME));
                writeSpssData(writer, surveyId, answerIds, baseColumns, variables);
                writer.flush();
                zip.closeEntry();
                // 2. 写入语法脚本，依赖写数据时记录的宽度
                zip.putNextEntry(new ZipEntry(SurveySpssExportUtils.SYNTAX_FILENAME));
                SurveySpssExportUtils.writeSyntax(writer, variables);
                writer.flush();
                zip.closeEntry();
            }
        });
        return new SurveyExportFileRespBO(file, SurveyAnswerExportUtils.buildFilename(survey, "SPSS", ".zip"));
    }

    /**
     * 分批查询答卷，并写入 SPSS 数据文件
     */
    private void writeSpssData(Writer writer, Long surveyId, List<Long> answerIds,
                               List<SurveyAnswerExportUtils.BaseColumn> baseColumns,
                               List<SurveySpssExportUtils.Variable> variables) throws IOException {
        SurveySpssExportUtils.writeDataHead(writer, variables);
        Map<Integer, Map<String, SurveyQuestion>> versionQuestionMap = new HashMap<>();
        int no = 0;
        for (List<Long> batchIds : ListUtil.partition(answerIds, SurveyAnswerMapper.BATCH_SIZE)) {
            for (SurveyAnswerRespVO answer : getExportAnswerList(batchIds, baseColumns)) {
                SurveySpssExportUtils.writeDataRow(writer, variables, ++no, answer, versionQuestionMap.computeIfAbsent(
                        answer.getVersion(), version -> getQuestionMap(surveyId, version)));
            }
        }
    }

    /**
     * 获得要导出的答卷编号，超出单次导出上限时抛出异常
     *
     * @param surveyId 问卷编号
     * @param ids 指定的答卷编号，只保留属于该问卷的；为空时按查询条件获得
     * @param reqVO 查询条件
     * @return 答卷编号列表
     */
    private List<Long> resolveExportAnswerIds(Long surveyId, Collection<Long> ids, SurveyAnswerPageReqVO reqVO) {
        List<Long> answerIds = CollUtil.isEmpty(ids) ? getAnswerIdList(reqVO) : filterSurveyAnswerIds(surveyId, ids);
        if (answerIds.size() > surveyProperties.getMaxExportAnswerCount()) {
            throw exception(EXPORT_ANSWER_COUNT_EXCEEDED, surveyProperties.getMaxExportAnswerCount());
        }
        return answerIds;
    }

    /**
     * 过滤出属于指定问卷的答卷编号，去重并保持传入的顺序
     */
    private List<Long> filterSurveyAnswerIds(Long surveyId, Collection<Long> ids) {
        Set<Long> surveyAnswerIds = convertSet(answerMapper.selectSimpleListByIds(ids),
                SurveyAnswerDO::getId, answer -> surveyId.equals(answer.getSurveyId()));
        return filterList(new LinkedHashSet<>(ids), surveyAnswerIds::contains);
    }

    /**
     * 构建导出的固定列
     */
    private List<SurveyAnswerExportUtils.BaseColumn> buildBaseColumns(SurveyDO survey, SurveyAnswerExportReqVO reqVO) {
        return SurveyAnswerExportUtils.buildBaseColumns(survey, isAnonymousSurvey(survey.getId()),
                isEvaluationEnabled(survey.getId()), reqVO.getColumns());
    }

    /**
     * 构建导出的题目列，覆盖全部历史版本
     */
    private List<SurveyAnswerExportUtils.QuestionColumn> buildQuestionColumns(SurveyAnswerExportReqVO reqVO) {
        return SurveyAnswerExportUtils.buildQuestionColumns(versionService.getMergedQuestionMap(reqVO.getSurveyId()).values(),
                Boolean.TRUE.equals(reqVO.getExpandMultiple()), reqVO.getColumns());
    }

    /**
     * 将答卷以 Excel 写入输出流；边查询边写入，避免全部数据行留在内存
     */
    private void writeAnswerExcel(OutputStream outputStream, SurveyDO survey, SurveyAnswerExportReqVO reqVO,
                                  List<Long> answerIds) {
        List<SurveyAnswerExportUtils.BaseColumn> baseColumns = buildBaseColumns(survey, reqVO);
        List<SurveyAnswerExportUtils.QuestionColumn> questionColumns = buildQuestionColumns(reqVO);
        try (ExcelWriter excelWriter = FesodSheet.write(outputStream)
                .autoCloseStream(false) // 不要自动关闭，交给调用方自己处理
                .registerWriteHandler(new ColumnWidthMatchStyleStrategy()) // 列宽策略同 ExcelUtils
                .head(SurveyAnswerExportUtils.buildHeads(baseColumns, questionColumns)).build()) {
            WriteSheet writeSheet = FesodSheet.writerSheet("答卷").build();
            // 先写入表头，没有答卷时也能生成有效的文件
            excelWriter.write(Collections.emptyList(), writeSheet);
            forEachAnswerRows(reqVO, answerIds, baseColumns, questionColumns,
                    rows -> excelWriter.write(rows, writeSheet));
        }
    }

    /**
     * 分批查询答卷，并构建为数据行
     *
     * @param consumer 每批数据行的处理逻辑；处理后不再保留，避免内存溢出
     */
    @SneakyThrows
    private void forEachAnswerRows(SurveyAnswerExportReqVO reqVO, List<Long> answerIds,
                                   List<SurveyAnswerExportUtils.BaseColumn> baseColumns,
                                   List<SurveyAnswerExportUtils.QuestionColumn> questionColumns,
                                   VoidFunc1<List<List<Object>>> consumer) {
        Long surveyId = reqVO.getSurveyId();
        Map<Integer, Map<String, SurveyQuestion>> versionQuestionMap = new HashMap<>();
        Map<Integer, Map<String, Map<String, BigDecimal>>> versionScoreMap = new HashMap<>();
        for (List<Long> batchIds : ListUtil.partition(answerIds, SurveyAnswerMapper.BATCH_SIZE)) {
            List<List<Object>> rows = new ArrayList<>(batchIds.size());
            for (SurveyAnswerRespVO answer : getExportAnswerList(batchIds, baseColumns)) {
                Map<String, SurveyQuestion> questionMap = versionQuestionMap.computeIfAbsent(answer.getVersion(),
                        version -> getQuestionMap(surveyId, version));
                Map<String, Map<String, BigDecimal>> scoreMap = !Boolean.TRUE.equals(reqVO.getExportScore())
                        ? Collections.emptyMap() : versionScoreMap.computeIfAbsent(answer.getVersion(),
                        version -> SurveyAnswerExportUtils.getOptionScoreMap(versionService.getSchema(surveyId, version)));
                rows.add(SurveyAnswerExportUtils.buildRow(answer, baseColumns, questionColumns, questionMap, scoreMap));
            }
            consumer.call(rows);
        }
    }

    /**
     * 查询一批要导出的答卷；导出微信 OpenID 时才填充，匿名答卷的填报对象已隐藏，不会查出
     */
    private List<SurveyAnswerRespVO> getExportAnswerList(List<Long> ids, List<SurveyAnswerExportUtils.BaseColumn> baseColumns) {
        List<SurveyAnswerRespVO> answers = getAnswerList(ids);
        if (!anyMatch(baseColumns, column -> SurveyAnswerExportUtils.COLUMN_WECHAT_OPENID.equals(column.getKey()))) {
            return answers;
        }
        Map<Long, String> openidMap = respondentService.getWechatOpenidMap(convertSet(answers,
                SurveyAnswerRespVO::getRespondentId, answer -> answer.getRespondentId() != null));
        answers.forEach(answer -> MapUtils.findAndThen(openidMap, answer.getRespondentId(), answer::setWechatOpenid));
        return answers;
    }

    /**
     * 获得指定版本的题目，用于将答案翻译为文案，因此包含已停用的动态选项
     */
    private Map<String, SurveyQuestion> getQuestionMap(Long surveyId, Integer version) {
        SurveySchema schema = versionService.getSchema(surveyId, version);
        optionSourceService.fillHistoryOptions(Collections.singletonList(schema));
        return SurveySchemaUtils.getQuestionMap(schema);
    }

    @Override
    public SurveyExportFileRespBO exportAnswerWord(SurveyAnswerWordExportReqVO reqVO, Long userId) {
        // 1.1 校验权限与模板
        Long surveyId = reqVO.getSurveyId();
        SurveyDO survey = permissionService.validateSurveyReadable(surveyId, userId);
        String templateUrl = SurveySettingUtils.getCollect(survey).getWordPrintTemplateUrl();
        if (StrUtil.isEmpty(templateUrl)) {
            throw exception(WORD_TEMPLATE_NOT_CONFIGURED);
        }
        // 1.2 查询答卷，不属于该问卷的忽略
        List<SurveyAnswerRespVO> answers = getAnswerList(filterSurveyAnswerIds(surveyId, reqVO.getIds()));
        if (CollUtil.isEmpty(answers)) {
            throw exception(ANSWER_NOT_EXISTS);
        }
        // 1.3 读取模板；只读取已登记的文件，不按地址发起请求
        byte[] template = fileApi.getFileContentByUrl(StrUtil.subBefore(StrUtil.subBefore(templateUrl, "?", false), "#", false),
                SurveyWordPrintUtils.TEMPLATE_MAX_SIZE);
        if (ArrayUtil.isEmpty(template) || !SurveyWordPrintUtils.isValidTemplate(template)) {
            throw exception(WORD_TEMPLATE_READ_FAIL);
        }

        // 2. 准备渲染逻辑；选项文案按答卷所属版本翻译，已删除的题目替换为空串
        boolean anonymous = isAnonymousSurvey(surveyId);
        Set<String> questionKeys = versionService.getMergedQuestionMap(surveyId).keySet();
        Map<Integer, Map<String, SurveyQuestion>> versionQuestionMap = new HashMap<>();
        Function<SurveyAnswerRespVO, byte[]> renderer = answer -> SurveyWordPrintUtils.render(template,
                SurveyWordPrintUtils.buildVariables(survey, answer, anonymous, questionKeys, versionQuestionMap.computeIfAbsent(
                        answer.getVersion(), version -> getQuestionMap(surveyId, version))));
        String title = SurveyAnswerExportUtils.getFilenameTitle(survey);

        // 3.1 一份：直接输出文档；匿名时不输出答卷编号
        if (answers.size() == 1) {
            SurveyAnswerRespVO answer = answers.get(0);
            File file = writeTempFile(".docx", outputStream -> outputStream.write(renderer.apply(answer)));
            return new SurveyExportFileRespBO(file, title + "_答卷" + (anonymous ? 1 : answer.getId()) + ".docx");
        }
        // 3.2 多份：逐份写入压缩包，内存里最多只有一份文档
        File file = writeTempFile(".zip", outputStream -> {
            try (ZipOutputStream zip = new ZipOutputStream(outputStream, StandardCharsets.UTF_8)) {
                for (int i = 0; i < answers.size(); i++) {
                    SurveyAnswerRespVO answer = answers.get(i);
                    writeZipEntry(zip, anonymous ? "答卷" + (i + 1) + ".docx" : "答卷_" + answer.getId() + ".docx",
                            renderer.apply(answer));
                }
            }
        });
        return new SurveyExportFileRespBO(file, title + "_Word套打.zip");
    }

    @Override
    public SurveyExportFileRespBO exportAnswerAttachment(Long surveyId, Collection<Long> ids, String attachmentNameTemplate,
                                                         Long userId) {
        SurveyDO survey = permissionService.validateSurveyReadable(surveyId, userId);
        // 1. 收集附件，没有时不生成文件
        List<Long> answerIds = resolveExportAnswerIds(surveyId, ids, new SurveyAnswerPageReqVO().setSurveyId(surveyId)
                .setStatus(SurveyAnswerStatusEnum.VALID.getStatus()));
        List<SurveyAnswerExportUtils.Attachment> attachments = getAttachmentList(surveyId, answerIds, attachmentNameTemplate);
        if (CollUtil.isEmpty(attachments)) {
            throw exception(EXPORT_ATTACHMENT_EMPTY);
        }

        // 2. 写入压缩包，全部读取失败时视为没有附件
        File file = writeTempFile(".zip", outputStream -> {
            try (ZipOutputStream zip = new ZipOutputStream(outputStream, StandardCharsets.UTF_8)) {
                if (writeAttachments(zip, "", attachments) == 0) {
                    throw exception(EXPORT_ATTACHMENT_EMPTY);
                }
            }
        });
        return new SurveyExportFileRespBO(file, SurveyAnswerExportUtils.buildFilename(survey, "附件", ".zip"));
    }

    /**
     * 写入临时文件，失败时删除
     */
    @SneakyThrows
    private static File writeTempFile(String extension, VoidFunc1<OutputStream> writer) {
        File file = Files.createTempFile("survey-export-", extension).toFile();
        try (OutputStream outputStream = new BufferedOutputStream(Files.newOutputStream(file.toPath()))) {
            writer.call(outputStream);
        } catch (Throwable e) {
            FileUtil.del(file);
            throw e;
        }
        return file;
    }

    /**
     * 将附件写入压缩包，并记录读取失败的文件；逐个读取，内存里最多只有一个附件，避免内存溢出
     *
     * @param folder 附件所在目录，以 / 结尾；为空串时写入根目录
     * @return 成功写入的附件数量
     */
    private int writeAttachments(ZipOutputStream zip, String folder,
                                 List<SurveyAnswerExportUtils.Attachment> attachments) throws IOException {
        // 1. 写入附件，读取失败的先跳过；答案里的大小由前端上报，因此按实际大小再校验一次
        List<String> failedNames = new ArrayList<>();
        long totalSize = 0;
        for (SurveyAnswerExportUtils.Attachment attachment : attachments) {
            byte[] content = fileApi.getFileContentByUrl(attachment.getUrl(), Long.MAX_VALUE);
            if (ArrayUtil.isEmpty(content)) {
                failedNames.add(attachment.getEntryName());
                continue;
            }
            totalSize += content.length;
            validateAttachmentTotalSize(totalSize);
            writeZipEntry(zip, folder + attachment.getEntryName(), content);
        }

        // 2. 写入失败清单
        if (CollUtil.isNotEmpty(failedNames)) {
            log.warn("[writeAttachments][附件读取失败，已跳过 count({})]", failedNames.size());
            writeZipEntry(zip, folder + SurveyAnswerExportUtils.ATTACHMENT_FAILED_FILENAME,
                    StrUtil.utf8Bytes(StrUtil.join("\r\n", failedNames)));
        }
        return attachments.size() - failedNames.size();
    }

    /**
     * 校验单次导出的附件总大小
     *
     * @param totalSize 总大小，单位：字节
     */
    @VisibleForTesting
    void validateAttachmentTotalSize(long totalSize) {
        Integer maxTotalMb = surveyProperties.getMaxExportAttachmentTotalMb();
        if (totalSize > maxTotalMb * 1024L * 1024L) {
            throw exception(EXPORT_ATTACHMENT_SIZE_EXCEEDED, maxTotalMb);
        }
    }

    /**
     * 向压缩包写入一个文件
     */
    private static void writeZipEntry(ZipOutputStream zip, String name, byte[] content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }

    /**
     * 收集要导出的附件；数量或总大小超出单次导出上限时，在读取文件之前抛出异常
     */
    private List<SurveyAnswerExportUtils.Attachment> getAttachmentList(Long surveyId, List<Long> answerIds,
                                                                      String attachmentNameTemplate) {
        // 1. 获得附件类题目
        Map<String, String> questionNames = SurveyAnswerExportUtils.getAttachmentQuestionNameMap(
                versionService.getMergedQuestionMap(surveyId).values());
        if (CollUtil.isEmpty(questionNames)) {
            return Collections.emptyList();
        }

        // 2. 分批查询答卷，收集附件
        SurveyAnswerExportUtils.AttachmentCollector collector = new SurveyAnswerExportUtils.AttachmentCollector(
                surveyId, questionNames, isAnonymousSurvey(surveyId), attachmentNameTemplate);
        Map<Integer, Map<String, SurveyQuestion>> versionQuestionMap = new HashMap<>();
        for (List<Long> batchIds : ListUtil.partition(answerIds, SurveyAnswerMapper.BATCH_SIZE)) {
            for (SurveyAnswerRespVO answer : getAnswerList(batchIds)) {
                collector.collect(answer, versionQuestionMap.computeIfAbsent(answer.getVersion(),
                        version -> getQuestionMap(surveyId, version)));
            }
        }

        // 3. 校验数量与总大小
        List<SurveyAnswerExportUtils.Attachment> attachments = collector.getAttachments();
        if (attachments.size() > surveyProperties.getMaxExportAttachmentCount()) {
            throw exception(EXPORT_ATTACHMENT_COUNT_EXCEEDED, surveyProperties.getMaxExportAttachmentCount());
        }
        validateAttachmentTotalSize(attachments.stream().mapToLong(SurveyAnswerExportUtils.Attachment::getSize).sum());
        return attachments;
    }

    // ========== 填报表单 ==========

    @Override
    public SurveyCollectStateRespBO getCollectState(SurveyDO survey) {
        return getCollectState(survey, LocalDateTime.now());
    }

    /**
     * 获得指定时间的收集状态
     */
    @VisibleForTesting
    SurveyCollectStateRespBO getCollectState(SurveyDO survey, LocalDateTime now) {
        if (!SurveyStatusEnum.COLLECTING.getStatus().equals(survey.getStatus())) {
            return buildClosedState(survey, SurveyCollectStateEnum.PAUSED, "问卷已暂停收集");
        }
        if (survey.getStartTime() != null && survey.getStartTime().isAfter(now)) {
            return new SurveyCollectStateRespBO(SurveyCollectStateEnum.NOT_STARTED,
                    "问卷将于 " + survey.getStartTime().format(NORM_DATETIME_MINUTE_FORMATTER) + " 开始收集");
        }
        if (survey.getEndTime() != null && !survey.getEndTime().isAfter(now)) {
            return buildClosedState(survey, SurveyCollectStateEnum.ENDED, "问卷已结束收集");
        }
        SurveyDO.Collect collect = SurveySettingUtils.getCollect(survey);
        if (!SurveySettingUtils.isInAllowedPeriod(collect, now)) {
            return buildClosedState(survey, SurveyCollectStateEnum.NOT_IN_PERIOD,
                    "当前不在可填写时段（开放时间：" + SurveySettingUtils.formatAllowedPeriod(collect) + "）");
        }
        boolean full = survey.getMaxAnswerCount() > 0 && survey.getAnswerCount() >= survey.getMaxAnswerCount();
        if (full || optionQuotaService.isCollectStopped(survey.getId(),
                versionService.getSchema(survey.getId(), survey.getVersion()))) {
            return buildClosedState(survey, SurveyCollectStateEnum.FULL, "问卷名额已满");
        }
        return new SurveyCollectStateRespBO(SurveyCollectStateEnum.OPEN, null);
    }

    /**
     * 构建不可填写的状态，优先使用问卷设置的关闭提示
     */
    private static SurveyCollectStateRespBO buildClosedState(SurveyDO survey, SurveyCollectStateEnum state,
                                                            String defaultMessage) {
        return new SurveyCollectStateRespBO(state, StrUtil.blankToDefault(
                SurveySettingUtils.getCollect(survey).getClosedMessage(), defaultMessage));
    }

    @Override
    public void validateShareOpen(SurveyDO survey) {
        SurveyCollectStateRespBO state = getCollectState(survey);
        if (state.getState() != SurveyCollectStateEnum.OPEN) {
            throw exception(SHARE_NOT_OPEN, SurveyTextUtils.toPlainText(state.getMessage()));
        }
    }

    @Override
    public boolean isCaptchaRequired(SurveyDO survey, String userIp) {
        SurveyDO.Collect collect = SurveySettingUtils.getCollect(survey);
        if (!Boolean.TRUE.equals(collect.getCaptchaEnabled())) {
            return false;
        }
        if (collect.getCaptchaAfterCount() == null) {
            return true;
        }
        return answerMapper.selectCountBySurveyIdAndUserIp(survey.getId(), userIp, null) >= collect.getCaptchaAfterCount();
    }

    @Override
    public boolean isDeviceLimited(SurveyDO survey, String deviceId) {
        SurveyDO.Collect collect = SurveySettingUtils.getCollect(survey);
        if (!SurveySettingUtils.isDeviceLimitEnabled(collect) || StrUtil.isEmpty(deviceId)) {
            return false;
        }
        LocalDateTime beginTime = SurveySettingUtils.getLimitBeginTime(collect.getDeviceLimitPeriod(), LocalDateTime.now());
        String key = SurveyIpLimitRedisDAO.formatDeviceKey(survey.getId(), collect.getDeviceLimitPeriod(), beginTime, deviceId);
        return ipLimitRedisDAO.getCount(key) >= collect.getDeviceLimitCount();
    }

    @Override
    public boolean isWechatLimited(SurveyDO survey, String openid) {
        if (!SurveySettingUtils.isWechatLimitEnabled(survey) || StrUtil.isEmpty(openid)) {
            return false;
        }
        SurveyDO.Collect collect = SurveySettingUtils.getCollect(survey);
        LocalDateTime beginTime = SurveySettingUtils.getLimitBeginTime(collect.getWechatLimitPeriod(), LocalDateTime.now());
        String key = SurveyIpLimitRedisDAO.formatWechatKey(survey.getId(), collect.getWechatLimitPeriod(), beginTime, openid);
        return ipLimitRedisDAO.getCount(key) >= collect.getWechatLimitCount();
    }

    @Override
    public SurveyFormRespVO getForm(SurveyDO survey) {
        return getForm(survey, null, null);
    }

    @Override
    public SurveyFormRespVO getForm(SurveyDO survey, Long userId, SurveyRespondentDO respondent, String wechatOpenid) {
        // 1. 构建表单
        SurveyVersionDO version = versionService.getVersion(survey.getId(), survey.getVersion());
        SurveySchema schema = optionSourceService.resolveSchemaOptions(
                versionService.getSchema(survey.getId(), survey.getVersion()));
        SurveyDO.Collect collect = SurveySettingUtils.getCollect(survey);
        boolean submitConfirmEnabled = Boolean.TRUE.equals(collect.getSubmitConfirmEnabled());
        SurveyFormRespVO respVO = new SurveyFormRespVO().setCode(survey.getCode()).setVersion(version.getVersion())
                .setTitle(version.getTitle()).setDescription(version.getDescription()).setAnonymous(version.getAnonymous())
                .setQuotas(optionQuotaService.getPublicQuotaList(survey.getId(), schema))
                .setSchema(SurveySchemaUtils.stripForPublic(schema))
                .setMaxUploadMb(getMaxUploadMb()).setOcrEnabled(ocrService.isEnabled()).setServerTime(LocalDateTime.now())
                .setAnswerTimeLimit(collect.getAnswerTimeLimit()).setMinAnswerDuration(collect.getMinAnswerDuration())
                .setSwitchScreenMonitorEnabled(SurveySettingUtils.isSwitchScreenMonitorEnabled(survey))
                .setMaxSwitchScreenCount(SurveySettingUtils.getMaxSwitchScreenCount(survey))
                .setSubmitConfirmEnabled(submitConfirmEnabled)
                .setSubmitConfirmMessage(submitConfirmEnabled ? collect.getSubmitConfirmMessage() : null)
                .setWechatOnly(SurveySettingUtils.isWechatOnly(survey))
                .setWechatAuthEnabled(SurveySettingUtils.isWechatAuthEnabled(survey))
                .setWechatShareTitle(collect.getWechatShareTitle()).setWechatShareDesc(collect.getWechatShareDesc())
                .setWechatShareImage(collect.getWechatShareImage());

        // 2. 填充实时票数与预填答案
        respVO.setVoteStats(getVoteStatMap(survey.getId(), schema));
        fillDraft(respVO, survey, schema, userId, respondent, wechatOpenid);
        return respVO;
    }

    /**
     * 获得作答页展示的实时票数，只包含聚合数字
     *
     * 匿名问卷不公开票数：答卷较少时，前后两次结果相减就能得到某个人的选择
     *
     * @return 票数 Map，Key 为题目 Key；没有题目开启，或问卷匿名时返回 null
     */
    private Map<String, SurveyFormRespVO.QuestionVoteStat> getVoteStatMap(Long surveyId, SurveySchema schema) {
        List<String> questionKeys = convertList(schema.getQuestions(), SurveyQuestion::getKey,
                SurveyValueUtils::isVoteStatShown);
        if (questionKeys.isEmpty() || isAnonymousSurvey(surveyId)) {
            return null;
        }
        Map<String, SurveyFormRespVO.QuestionVoteStat> voteStats = new LinkedHashMap<>();
        for (SurveyQuestionStatRespVO stat : statisticsService.getVoteStatList(surveyId, questionKeys)) {
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (SurveyQuestionStatRespVO.Option option : CollUtil.emptyIfNull(stat.getOptions())) {
                if (option.getCount() > 0) {
                    counts.put(option.getKey(), option.getCount().intValue());
                }
            }
            voteStats.put(stat.getQuestionKey(), new SurveyFormRespVO.QuestionVoteStat()
                    .setTotal(stat.getAnswerCount().intValue()).setCounts(counts));
        }
        return voteStats;
    }

    /**
     * 填充预填答案：优先取云端暂存草稿，其次取上次提交的有效答卷；当前版本已删除的题目，以及提交时才生成的随机编号不返回
     */
    private void fillDraft(SurveyFormRespVO respVO, SurveyDO survey, SurveySchema schema,
                           Long userId, SurveyRespondentDO respondent, String wechatOpenid) {
        String identity = SurveyAnswerDraftRedisDAO.buildIdentity(userId, respondent, wechatOpenid);
        boolean tempSaveEnabled = identity != null && SurveySettingUtils.isTempSaveEnabled(survey);
        respVO.setTempSaveEnabled(tempSaveEnabled);
        if (identity == null) {
            return;
        }
        Set<String> questionKeys = convertSet(schema.getQuestions(), SurveyQuestion::getKey,
                question -> !SurveyQuestionTypeEnum.RANDOM_NUMBER.getType().equals(question.getType()));
        // 1. 云端暂存草稿
        SurveyAnswerDraftRedisDAO.DraftData draft = tempSaveEnabled
                ? answerDraftRedisDAO.get(survey.getId(), identity) : null;
        if (draft != null) {
            // 没有可用的答案时也要恢复，避免刷新后清零
            respVO.setDraftSwitchScreenCount(draft.getSwitchScreenCount());
            Map<String, Object> draftAnswers = SurveyShareQueryUtils.filterAnswers(draft.getAnswers(), questionKeys);
            if (MapUtil.isNotEmpty(draftAnswers)) {
                respVO.setDraftAnswers(draftAnswers).setDraftSource(SurveyDraftSourceEnum.DRAFT.getSource())
                        .setDraftDuration(draft.getDuration());
                return;
            }
        }
        // 2. 上次提交的有效答卷
        if (!SurveySettingUtils.isFillLastAnswer(survey)) {
            return;
        }
        SurveyAnswerDO lastAnswer = getLastValidAnswer(survey.getId(), userId, respondent, wechatOpenid);
        if (lastAnswer == null) {
            return;
        }
        Map<String, Object> lastAnswers = SurveyShareQueryUtils.filterAnswers(lastAnswer.getAnswers(), questionKeys);
        if (MapUtil.isNotEmpty(lastAnswers)) {
            respVO.setDraftAnswers(lastAnswers).setDraftSource(SurveyDraftSourceEnum.LAST_ANSWER.getSource());
        }
    }

    /**
     * 获得填写人上次提交的有效答卷；没有员工、填报对象身份时，取该微信号提交时登记的填报对象
     */
    private SurveyAnswerDO getLastValidAnswer(Long surveyId, Long userId, SurveyRespondentDO respondent,
                                              String wechatOpenid) {
        if (userId != null) {
            return answerMapper.selectLatestValidBySurveyIdAndUserId(surveyId, userId);
        }
        SurveyRespondentDO lastRespondent = respondent != null ? respondent : respondentService.getRespondentByExtKey(
                surveyId, SurveyRespondentUtils.WECHAT_KEY_PREFIX + wechatOpenid);
        return lastRespondent != null
                ? answerMapper.selectLatestValidBySurveyIdAndRespondentId(surveyId, lastRespondent.getId()) : null;
    }

    @Override
    public SurveyFormQuotaRespVO getFormQuota(SurveyDO survey) {
        return new SurveyFormQuotaRespVO(survey.getVersion(), LocalDateTime.now(), optionQuotaService.getPublicQuotaList(
                survey.getId(), versionService.getSchema(survey.getId(), survey.getVersion())));
    }

    @Override
    public List<SurveyOption> searchOptionList(SurveyDO survey, Integer version, String questionKey, String keyword,
                                               Integer limit) {
        // 1. 校验版本；打开表单后重新发布的，仍按打开时的版本搜索
        Integer validVersion = ObjUtil.defaultIfNull(version, survey.getVersion());
        if (versionService.getVersion(survey.getId(), validVersion) == null) {
            throw exception(SHARE_VERSION_OUTDATED);
        }

        // 2. 搜索
        return optionSourceService.searchOptionList(versionService.getSchema(survey.getId(), validVersion),
                questionKey, keyword, limit);
    }

    @Override
    public List<SurveyPortalUserSimpleRespVO> getSimpleUserList() {
        // 填写人需要能选到全部同事，因此忽略数据权限；只返回昵称与部门，不包含联系方式
        return DataPermissionUtils.executeIgnore(() -> {
            List<AdminUserRespDTO> users = adminUserApi.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus());
            Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(users, AdminUserRespDTO::getDeptId));
            return convertList(users, user -> {
                SurveyPortalUserSimpleRespVO respVO = new SurveyPortalUserSimpleRespVO().setId(user.getId())
                        .setNickname(user.getNickname()).setDeptId(user.getDeptId());
                MapUtils.findAndThen(deptMap, user.getDeptId(), dept -> respVO.setDeptName(dept.getName()));
                return respVO;
            });
        });
    }

    @Override
    public List<SurveyPortalDeptSimpleRespVO> getSimpleDeptList() {
        List<DeptRespDTO> depts = DataPermissionUtils.executeIgnore(
                () -> deptApi.getChildDeptList(DEPT_ROOT_ID));
        return convertList(depts, dept -> new SurveyPortalDeptSimpleRespVO().setId(dept.getId())
                .setName(dept.getName()).setParentId(dept.getParentId()), dept -> CommonStatusEnum.isEnable(dept.getStatus()));
    }

    @Override
    public Integer getMaxUploadMb() {
        return surveyProperties.getMaxUploadMb();
    }

    // ========== 供模块内其它 Service 查询，不校验权限 ==========

    @Override
    public boolean isAnonymousSurvey(Long surveyId) {
        List<SurveyVersionDO> versions = versionService.getVersionListBySurveyId(surveyId);
        if (CollUtil.isEmpty(versions)) {
            return false;
        }
        if (Boolean.TRUE.equals(versions.get(0).getAnonymous())) {
            return true;
        }
        // 匿名开关在有答卷后不能修改；只有历史版本匿名时，再确认是否真的收过匿名答卷
        return CollUtil.contains(versions, version -> Boolean.TRUE.equals(version.getAnonymous()))
                && answerMapper.selectCountBySurveyIdAndAnonymous(surveyId, true) > 0;
    }

    @Override
    public SurveyAnswerDO validateAnswerExists(Long id) {
        SurveyAnswerDO answer = answerMapper.selectById(id);
        if (answer == null) {
            throw exception(ANSWER_NOT_EXISTS);
        }
        return answer;
    }

    @Override
    public List<SurveyAnswerDO> getAnswerListBySurveyIdAndUserId(Long surveyId, Long userId) {
        return answerMapper.selectListBySurveyIdAndUserId(surveyId, userId);
    }

    @Override
    public SurveyAnswerDO getAnswerByClientAnswerId(Long surveyId, String clientAnswerId, Long userId) {
        return answerMapper.selectBySurveyIdAndClientAnswerIdAndUserId(surveyId, clientAnswerId, userId);
    }

    @Override
    public PageResult<SurveyOpenSyncAnswerRespVO> getSyncAnswerPage(Long surveyId,
                                                                    SurveyOpenSyncAnswerPageReqVO pageReqVO) {
        // 1. 查询当前页的答卷编号
        boolean anonymous = isAnonymousSurvey(surveyId);
        SurveyAnswerQueryReqBO query = new SurveyAnswerQueryReqBO().setSurveyId(surveyId).setAnonymous(anonymous)
                .setStatuses(Boolean.TRUE.equals(pageReqVO.getIncludeInvalid())
                        ? Arrays.asList(SurveyAnswerStatusEnum.VALID.getStatus(), SurveyAnswerStatusEnum.INVALID.getStatus())
                        : Collections.singletonList(SurveyAnswerStatusEnum.VALID.getStatus()))
                .setEndTime(buildTimeRange(anonymous, pageReqVO.getStartTime(), pageReqVO.getEndTime()))
                .setUpdateTime(buildTimeRange(anonymous, pageReqVO.getUpdateTimeStart(), pageReqVO.getUpdateTimeEnd()));
        PageResult<SurveyAnswerDO> pageResult = answerMapper.selectIdPage(pageReqVO, query);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }

        // 2. 查询完整答卷，此时已隐藏匿名答卷的身份；答案按所属版本翻译为文本
        List<SurveyAnswerDO> answerList = selectListInOrder(convertList(pageResult.getList(), SurveyAnswerDO::getId));
        Map<Long, SurveyAnswerDO> answerMap = convertMap(answerList, SurveyAnswerDO::getId);
        Map<Integer, Map<String, SurveyQuestion>> versionQuestionMap = new HashMap<>();
        return new PageResult<>(BeanUtils.toBean(buildAnswerList(answerList, SurveyAnswerRespVO.class),
                SurveyOpenSyncAnswerRespVO.class, respVO -> {
            respVO.setAnswerTexts(buildAnswerTexts(versionQuestionMap.computeIfAbsent(respVO.getVersion(),
                    version -> getQuestionMap(surveyId, version)), respVO.getAnswers()));
            // 匿名答卷的更新时间与提交时间一样，只精确到天
            LocalDateTime updateTime = answerMap.get(respVO.getId()).getUpdateTime();
            respVO.setUpdateTime(Boolean.TRUE.equals(respVO.getAnonymous())
                    ? LocalDateTimeUtil.beginOfDay(updateTime) : updateTime);
        }), pageResult.getTotal());
    }

    /**
     * 把答案翻译为文本，按题序排列，不含未作答的题目
     */
    private static Map<String, String> buildAnswerTexts(Map<String, SurveyQuestion> questionMap, Map<String, Object> answers) {
        Map<String, String> texts = new LinkedHashMap<>();
        questionMap.forEach((key, question) -> {
            Object answer = answers.get(key);
            if (answer != null) {
                texts.put(key, SurveyAnswerUtils.format(question, answer));
            }
        });
        return texts;
    }

    @Override
    public List<SurveyAnswerDO> getMatchedAnswerList(SurveyAnswerQueryReqBO query,
                                                     BiPredicate<SurveyAnswerDO, SurveySchema> predicate, int limit) {
        Map<Integer, SurveySchema> schemaMap = new HashMap<>();
        List<SurveyAnswerDO> result = new ArrayList<>();
        Long lastId = null;
        while (true) {
            // 1. 按编号倒序读取一批答卷
            List<SurveyAnswerDO> answers = answerMapper.selectBatchList(query, false, lastId, SurveyAnswerMapper.BATCH_SIZE);

            // 2. 逐份匹配，取够数量后提前结束，不再读取后面的批次
            for (SurveyAnswerDO answer : answers) {
                SurveySchema schema = schemaMap.computeIfAbsent(answer.getVersion(),
                        version -> versionService.getSchema(query.getSurveyId(), version));
                if (!predicate.test(answer, schema)) {
                    continue;
                }
                result.add(answer);
                if (result.size() >= limit) {
                    return result;
                }
            }

            // 3. 不足一批说明已读完，否则从本批最小的编号继续
            if (answers.size() < SurveyAnswerMapper.BATCH_SIZE) {
                return result;
            }
            lastId = CollUtil.getLast(answers).getId();
        }
    }

    @Override
    public void forEachValidAnswer(Long surveyId, String channelCode, BiConsumer<SurveyAnswerDO, SurveySchema> consumer) {
        SurveyAnswerQueryReqBO query = new SurveyAnswerQueryReqBO().setSurveyId(surveyId)
                .setStatus(SurveyAnswerStatusEnum.VALID.getStatus()).setChannelCode(StrUtil.emptyToNull(channelCode));
        Map<Integer, SurveySchema> schemaMap = new HashMap<>();
        answerMapper.forEachBatch(query, answers -> answers.forEach(answer ->
                consumer.accept(answer, schemaMap.computeIfAbsent(answer.getVersion(),
                        version -> versionService.getSchema(surveyId, version)))));
    }

    @Override
    public void forEachSimpleAnswerBatch(SurveyAnswerQueryReqBO query, Consumer<List<SurveyAnswerDO>> consumer) {
        answerMapper.forEachBatch(query, true, consumer);
    }

    @Override
    public Long getAnswerCount(Long surveyId, Integer status, LocalDateTime beginTime) {
        return answerMapper.selectCountByStatus(surveyId, status, beginTime);
    }

    @Override
    public Map<String, Long> getAnswerCountMapByChannelCode(Long surveyId) {
        return answerMapper.selectCountMapByChannelCode(surveyId);
    }

    @Override
    public Map<String, Long> getAnswerCountMapByDay(Long userId, LocalDateTime beginTime) {
        List<Map<String, Object>> rows = answerMapper.selectCountMapsByDay(userId, beginTime);
        return convertMap(rows, row -> DateUtil.formatDate(Convert.toDate(row.get("answer_date"))),
                row -> MapUtil.getLong(row, "answer_count"));
    }

    @Override
    public Set<Long> getAnsweredRespondentIds(Long surveyId, Collection<Long> respondentIds) {
        return convertSet(answerMapper.selectRespondentListBySurveyIdAndRespondentIds(surveyId, respondentIds),
                SurveyAnswerDO::getRespondentId);
    }

}

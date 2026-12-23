package cn.iocoder.yudao.module.report.service.ajreport.print;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetCodeRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintDataReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintDesignReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.core.print.AjPrintContentValidator;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONReader;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;

/**
 * AJ 打印模板（HiPrint）Service 实现类
 *
 * 打印模板与报表共用 report_aj_report 表（类型 print），有自己的菜单、接口、权限；所有读写都带类型条件，碰不到其它类型的报表。
 * 备注存在描述列，关联的数据集存在数据集登记里（至多一个），对外的版本号就是报表行的版本号
 *
 * 模板可选关联一个数据集，关联规则：
 * 1. 保存时不校验数据集的存在、状态，按提交的编码保存（同 Excel、Word、PDF 模板）；数据集删除时，取数报数据集不存在
 * 2. 取数只按库里保存的模板关联，请求不能指定数据集；查询参数格式同 Word、PDF 预览 {数据集编码: {参数名: 值}}，
 *    只取关联的数据集、且数据集声明过的参数（同匿名分享取数的参数范围），其余忽略。
 *    取数走 {@link AjDataSetService#getDataSetDataPage(String, Map)}，只读、超时、最大行数、结果缓存等限制同其它报表
 * 3. 业务调用方（如 MES 条码）直接传数据打印，不经过这里，不受关联影响
 * 4. 取数带上打开预览、设计器时的模板版本号，与库里的不一致时拒绝：另一处改绑数据集或修改版式后，旧页面不会拿旧版式、
 *    按旧数据集编码组织的查询条件去取新数据集的数据（新数据集取不到旧条件，等于不带条件取数），提示重新打开
 *
 * @author 芋道源码
 */
@Service
@Validated
public class AjPrintServiceImpl implements AjPrintService {

    @Resource
    private AjReportMapper reportMapper;

    @Resource
    private AjReportService reportService;
    @Resource
    private AjDataSetService dataSetService;

    @Override
    public Long createPrint(AjPrintSaveReqVO createReqVO) {
        // 1. 校验编码唯一、内容（内容规范化为只含 paper、template）
        validatePrintCodeUnique(createReqVO.getCode());
        String content = AjPrintContentValidator.validateAndNormalize(createReqVO.getContent());

        // 2. 插入：编号由新增生成、版本号取库列默认值 0；数据集编码为空串时不关联；并发创建同编码时由唯一索引兜底
        AjReportDO print = BeanUtils.toBean(createReqVO, AjReportDO.class, obj -> obj
                .setId(null).setVersion(null).setType(AjReportTypeEnum.PRINT.getType())
                .setDescription(createReqVO.getRemark()).setContent(content)
                .setSetCodes(toSetCodes(createReqVO.getSetCode())));
        reportMapper.insert(print);
        return print.getId();
    }

    @Override
    public void updatePrint(AjPrintSaveReqVO updateReqVO) {
        // 1. 校验存在、带版本号
        validatePrintExists(updateReqVO.getId());
        if (updateReqVO.getVersion() == null) {
            throw exception(AJ_PRINT_VERSION_CONFLICT);
        }

        // 2. 按版本号更新名称、备注：编号、编码、版本号、版式不写入（编码创建后不可改，版式、数据集在保存设计里改）；
        //    null 的字段不更新，备注传空串即清空
        AjReportDO updateObj = BeanUtils.toBean(updateReqVO, AjReportDO.class, obj -> obj
                .setId(null).setCode(null).setVersion(null).setContent(null)
                .setDescription(updateReqVO.getRemark()));
        if (reportMapper.updateByIdAndTypesAndVersion(updateReqVO.getId(), AjReportTypeEnum.PRINT_TYPES,
                updateReqVO.getVersion(), updateObj) == 0) {
            throw exception(AJ_PRINT_VERSION_CONFLICT);
        }
    }

    @Override
    public Integer designPrint(AjPrintDesignReqVO reqVO) {
        // 1. 校验存在、带版本号、内容
        validatePrintExists(reqVO.getId());
        if (reqVO.getVersion() == null) {
            throw exception(AJ_PRINT_VERSION_CONFLICT);
        }
        String content = AjPrintContentValidator.validateAndNormalize(reqVO.getContent());

        // 2. 按版本号更新：内容、数据集一条语句写入；名称、备注不动。
        //    数据集：null 沿用原关联（null 的字段不更新），空串解除关联（写入空数组）
        AjReportDO updateObj = new AjReportDO().setContent(content)
                .setSetCodes(reqVO.getSetCode() == null ? null : toSetCodes(reqVO.getSetCode()));
        if (reportMapper.updateByIdAndTypesAndVersion(reqVO.getId(), AjReportTypeEnum.PRINT_TYPES,
                reqVO.getVersion(), updateObj) == 0) {
            throw exception(AJ_PRINT_VERSION_CONFLICT);
        }
        // 返回新版本号：设计器连续保存时带上它，与数据报表、大屏的保存设计接口一致
        return reqVO.getVersion() + 1;
    }

    @Override
    public void deletePrint(Long id) {
        // 校验存在
        validatePrintExists(id);
        // 删除：同一个事务里撤销它的分享，再逻辑删除，见 AjReportService#deleteReport
        reportService.deleteReport(id, AjReportTypeEnum.PRINT_TYPES);
    }

    @Override
    public Long copyPrint(AjPrintCopyReqVO copyReqVO) {
        // 1. 校验源模板存在、新编码唯一
        AjReportDO source = validatePrintExists(copyReqVO.getId());
        validatePrintCodeUnique(copyReqVO.getCode());

        // 2. 复制：编码、名称取请求；只从源模板带上备注、内容、数据集关联，内容同样规范化，不带上旧的外层键；
        //    其余列（状态、下载次数、可见范围、查询参数、版本号等）取库列默认值，审计字段由宿主按当前用户填充；分享不复制
        AjReportDO copy = BeanUtils.toBean(copyReqVO, AjReportDO.class, obj -> obj
                .setId(null).setType(AjReportTypeEnum.PRINT.getType()).setDescription(source.getDescription())
                .setContent(AjPrintContentValidator.validateAndNormalize(source.getContent()))
                .setSetCodes(source.getSetCodes()));
        reportMapper.insert(copy);
        return copy.getId();
    }

    /**
     * 校验打印模板存在：只认打印类型，报表的编号按不存在处理；返回的记录包含模板内容
     *
     * @param id 打印模板编号，为空时按不存在处理
     * @return 打印模板
     */
    @VisibleForTesting
    AjReportDO validatePrintExists(Long id) {
        AjReportDO print = id == null ? null : reportMapper.selectWithContentById(id, AjReportTypeEnum.PRINT_TYPES);
        if (print == null) {
            throw exception(AJ_PRINT_NOT_EXISTS);
        }
        return print;
    }

    /**
     * 校验编码在当前租户未删除的报表、打印模板里唯一（打印模板与报表共用一张表、一个编码空间）
     */
    @VisibleForTesting
    void validatePrintCodeUnique(String code) {
        if (reportMapper.selectMetaByCode(code) != null) {
            throw exception(AJ_PRINT_CODE_DUPLICATE);
        }
    }

    /**
     * 请求里的数据集编码转成数据集登记：为空（null、空白）时是空数组，即不关联
     */
    private static List<String> toSetCodes(String setCode) {
        return StrUtil.isBlank(setCode) ? new ArrayList<>() : new ArrayList<>(Collections.singletonList(setCode));
    }

    /**
     * 模板关联的数据集编码；未关联时返回 null
     */
    private static String getSetCode(AjReportDO print) {
        return CollUtil.getFirst(print.getSetCodes());
    }

    /**
     * 报表行转成打印模板的响应：备注存在描述列，关联的数据集是数据集登记的第一个
     */
    private static AjPrintRespVO toRespVO(AjReportDO print) {
        return print == null ? null : BeanUtils.toBean(print, AjPrintRespVO.class,
                respVO -> respVO.setRemark(print.getDescription()).setSetCode(getSetCode(print)));
    }

    @Override
    public AjPrintRespVO getPrint(Long id) {
        return id == null ? null : toRespVO(reportMapper.selectWithContentById(id, AjReportTypeEnum.PRINT_TYPES));
    }

    @Override
    public AjPrintRespVO getPrintByCode(String code) {
        AjReportDO print = StrUtil.isEmpty(code) ? null : reportMapper.selectWithContentByCode(code, AjReportTypeEnum.PRINT_TYPES);
        if (print == null || !CommonStatusEnum.isEnable(print.getStatus())) {
            throw exception(AJ_PRINT_NOT_EXISTS);
        }
        return toRespVO(print);
    }

    @Override
    public PageResult<AjReportRespVO> getPrintPage(AjReportPageReqVO pageReqVO) {
        PageResult<AjReportDO> pageResult = reportMapper.selectPage(pageReqVO, AjReportTypeEnum.PRINT_TYPES);
        return BeanUtils.toBean(pageResult, AjReportRespVO.class);
    }

    @Override
    public AjDataSetCodeRespVO getPrintDataSet(Long id) {
        String setCode = getSetCode(validatePrintExists(id));
        return StrUtil.isBlank(setCode) ? null : dataSetService.getDataSetByCode(setCode);
    }

    @Override
    public List<JSONObject> getPrintData(AjPrintDataReqVO reqVO) {
        // 1.1 校验模板存在、版本号与打开时的一致
        AjReportDO print = validatePrintExists(reqVO.getId());
        if (ObjUtil.notEqual(print.getVersion(), reqVO.getVersion())) {
            throw exception(AJ_PRINT_DATA_VERSION_CHANGED);
        }
        // 1.2 校验已关联数据集；数据集编码只取自库里的模板
        String setCode = getSetCode(print);
        if (StrUtil.isBlank(setCode)) {
            throw exception(AJ_PRINT_DATA_SET_NOT_BOUND);
        }
        // 2. 取数
        return getPrintData0(setCode, reqVO.getSetParam());
    }

    @Override
    public AjPrintRespVO getPrintForShare(Long id) {
        return getPrint(id);
    }

    @Override
    public List<JSONObject> getPrintDataForShare(Long id, String setParam) {
        // 1. 模板没有关联数据集时没有数据，只展示模板
        AjReportDO print = id == null ? null : reportMapper.selectMetaById(id, AjReportTypeEnum.PRINT_TYPES);
        if (print == null) {
            throw exception(AJ_PRINT_NOT_EXISTS);
        }
        String setCode = getSetCode(print);
        if (StrUtil.isBlank(setCode)) {
            return Collections.emptyList();
        }
        // 2. 按匿名分享取数：不采用调用方线程里的后台登录身份，见 AjShareSecurityUtils#executeAsShare
        return AjShareSecurityUtils.executeAsShare(() -> getPrintData0(setCode, setParam));
    }

    /**
     * 按模板关联的数据集取数：查询参数只取该数据集、且数据集声明过的参数
     */
    private List<JSONObject> getPrintData0(String setCode, String setParam) {
        // 1. 校验数据集存在
        AjDataSetCodeRespVO dataSet = dataSetService.getDataSetByCode(setCode);
        if (dataSet == null) {
            throw exception(AJ_DATA_SET_NOT_EXISTS);
        }

        // 2. 查询参数：只取关联的数据集、且数据集声明过的参数
        Map<String, Object> contextData = new LinkedHashMap<>();
        Object params = parseSetParam(setParam).get(setCode);
        if (params != null && !(params instanceof Map)) {
            throw exception(AJ_PRINT_SET_PARAM_INVALID, "数据集 " + setCode + " 的参数不是 JSON 对象");
        }
        if (params != null) {
            Set<String> allowNames = convertSet(CollUtil.emptyIfNull(dataSet.getDataSetParams()), AjDataSetCodeRespVO.Param::getName);
            ((Map<?, ?>) params).forEach((name, value) -> {
                if (allowNames.contains(String.valueOf(name))) {
                    contextData.put(String.valueOf(name), value);
                }
            });
        }

        // 3. 取数
        PageResult<JSONObject> page = dataSetService.getDataSetDataPage(setCode, contextData);
        return page == null || page.getList() == null ? Collections.emptyList() : page.getList();
    }

    /**
     * 解析查询参数：形如 {数据集编码: {参数名: 值}} 的 JSON 对象，同 Word 宽松解析，键可以不带引号、可以用单引号
     *
     * @return 为空、JSON 的 null 时返回空对象
     */
    private static Map<?, ?> parseSetParam(String setParam) {
        if (StrUtil.isBlank(setParam)) {
            return Collections.emptyMap();
        }
        try {
            Object parsed = JSON.parse(setParam, JSONReader.Feature.AllowUnQuotedFieldNames);
            if (parsed == null) {
                return Collections.emptyMap();
            }
            if (!(parsed instanceof Map)) {
                throw exception(AJ_PRINT_SET_PARAM_INVALID, "不是 JSON 对象");
            }
            return (Map<?, ?>) parsed;
        } catch (JSONException ex) {
            throw exception(AJ_PRINT_SET_PARAM_INVALID, "不是合法的 JSON");
        }
    }

}

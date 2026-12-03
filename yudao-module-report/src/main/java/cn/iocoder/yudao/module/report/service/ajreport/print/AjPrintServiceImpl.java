package cn.iocoder.yudao.module.report.service.ajreport.print;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetCodeRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintDataReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.print.AjPrintDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.print.AjPrintMapper;
import cn.iocoder.yudao.module.report.framework.ajreport.core.print.AjPrintContentValidator;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONReader;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;

/**
 * AJ 打印模板（HiPrint）Service 实现类
 *
 * 模板可选关联一个数据集（set_code），关联规则：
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
    private AjPrintMapper printMapper;

    @Resource
    private AjDataSetService dataSetService;

    @Override
    public Long createPrint(AjPrintSaveReqVO createReqVO) {
        // 1. 校验编码唯一、内容（内容规范化为只含 paper、template）
        validatePrintCodeUnique(createReqVO.getCode());
        String content = AjPrintContentValidator.validateAndNormalize(createReqVO.getContent());

        // 2. 插入：数据集编码为空串时不关联
        AjPrintDO print = BeanUtils.toBean(createReqVO, AjPrintDO.class, o -> o.setId(null).setVersion(null)
                .setContent(content).setSetCode(StrUtil.isBlank(createReqVO.getSetCode()) ? null : createReqVO.getSetCode()));
        printMapper.insert(print);
        return print.getId();
    }

    @Override
    public Integer updatePrint(AjPrintSaveReqVO updateReqVO) {
        // 1. 校验存在、带版本号、内容
        AjPrintDO exists = validatePrintExists(updateReqVO.getId());
        if (updateReqVO.getVersion() == null) {
            throw exception(AJ_PRINT_VERSION_CONFLICT);
        }
        String content = AjPrintContentValidator.validateAndNormalize(updateReqVO.getContent());
        // 数据集：null 沿用原关联，空串解除关联
        String setCode = updateReqVO.getSetCode() == null ? exists.getSetCode()
                : StrUtil.isBlank(updateReqVO.getSetCode()) ? null : updateReqVO.getSetCode();

        // 2. 带乐观锁更新：编码创建后不可改；跳过 null 字段，备注用空串覆盖才能清除；数据集编码为 null 时由 updateForSave 写入 null
        AjPrintDO updateObj = BeanUtils.toBean(updateReqVO, AjPrintDO.class, o -> o.setCode(null)
                .setContent(content).setSetCode(setCode).setRemark(StrUtil.nullToEmpty(updateReqVO.getRemark())));
        if (printMapper.updateForSave(updateObj) == 0) {
            throw exception(AJ_PRINT_VERSION_CONFLICT);
        }
        // 返回新版本号：设计器连续保存时带上它，与 Excel、Word、PDF 的保存接口一致；乐观锁插件更新成功后会写回 updateObj
        return updateObj.getVersion();
    }

    @Override
    public void deletePrint(Long id) {
        // 校验存在
        validatePrintExists(id);
        // 删除
        printMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long copyPrint(AjPrintCopyReqVO copyReqVO) {
        // 1. 校验源模板存在、新编码唯一
        AjPrintDO source = validatePrintExists(copyReqVO.getId());
        validatePrintCodeUnique(copyReqVO.getCode());

        // 2. 复制：编号、版本号、审计字段由插入重新生成；内容同样规范化，不带上旧的外层键；数据集关联原样带上
        AjPrintDO copy = BeanUtils.toBean(source, AjPrintDO.class, o -> o.setId(null)
                .setVersion(null).setCode(copyReqVO.getCode()).setName(copyReqVO.getName())
                .setContent(AjPrintContentValidator.validateAndNormalize(source.getContent())));
        copy.clean();
        printMapper.insert(copy);
        return copy.getId();
    }

    private AjPrintDO validatePrintExists(Long id) {
        AjPrintDO print = id == null ? null : printMapper.selectById(id);
        if (print == null) {
            throw exception(AJ_PRINT_NOT_EXISTS);
        }
        return print;
    }

    /**
     * 校验编码在当前租户未删除的模板里唯一；数据库不建唯一索引，并发创建同编码时不保证唯一
     */
    private void validatePrintCodeUnique(String code) {
        if (printMapper.selectByCode(code) != null) {
            throw exception(AJ_PRINT_CODE_DUPLICATE);
        }
    }

    @Override
    public AjPrintDO getPrint(Long id) {
        return printMapper.selectById(id);
    }

    @Override
    public AjPrintDO getPrintByCode(String code) {
        AjPrintDO print = StrUtil.isEmpty(code) ? null : printMapper.selectByCode(code);
        if (print == null) {
            throw exception(AJ_PRINT_NOT_EXISTS);
        }
        return print;
    }

    @Override
    public PageResult<AjPrintDO> getPrintPage(AjPrintPageReqVO pageReqVO) {
        return printMapper.selectPage(pageReqVO);
    }

    @Override
    public AjDataSetCodeRespVO getPrintDataSet(Long id) {
        AjPrintDO print = validatePrintExists(id);
        return StrUtil.isBlank(print.getSetCode()) ? null : dataSetService.getDataSetByCode(print.getSetCode());
    }

    @Override
    public List<JSONObject> getPrintData(AjPrintDataReqVO reqVO) {
        // 1.1 校验模板存在、版本号与打开时的一致
        AjPrintDO print = validatePrintExists(reqVO.getId());
        if (ObjUtil.notEqual(print.getVersion(), reqVO.getVersion())) {
            throw exception(AJ_PRINT_DATA_VERSION_CHANGED);
        }
        // 1.2 校验已关联数据集，数据集存在；数据集编码只取自库里的模板
        String setCode = print.getSetCode();
        if (StrUtil.isBlank(setCode)) {
            throw exception(AJ_PRINT_DATA_SET_NOT_BOUND);
        }
        AjDataSetCodeRespVO dataSet = dataSetService.getDataSetByCode(setCode);
        if (dataSet == null) {
            throw exception(AJ_DATA_SET_NOT_EXISTS);
        }

        // 2. 查询参数：只取关联的数据集、且数据集声明过的参数
        Map<String, Object> contextData = new LinkedHashMap<>();
        Object params = parseSetParam(reqVO.getSetParam()).get(setCode);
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

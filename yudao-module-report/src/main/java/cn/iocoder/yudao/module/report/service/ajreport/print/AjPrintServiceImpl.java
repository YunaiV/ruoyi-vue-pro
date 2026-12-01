package cn.iocoder.yudao.module.report.service.ajreport.print;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.print.AjPrintDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.print.AjPrintMapper;
import cn.iocoder.yudao.module.report.framework.ajreport.core.print.AjPrintContentValidator;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;

/**
 * AJ 打印模板（HiPrint）Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class AjPrintServiceImpl implements AjPrintService {

    @Resource
    private AjPrintMapper printMapper;

    @Override
    public Long createPrint(AjPrintSaveReqVO createReqVO) {
        // 1. 校验编码唯一、内容（内容规范化为只含 paper、template）
        validatePrintCodeUnique(createReqVO.getCode());
        String content = AjPrintContentValidator.validateAndNormalize(createReqVO.getContent());

        // 2. 插入
        AjPrintDO print = BeanUtils.toBean(createReqVO, AjPrintDO.class, o -> o.setId(null).setVersion(null)
                .setContent(content));
        printMapper.insert(print);
        return print.getId();
    }

    @Override
    public Integer updatePrint(AjPrintSaveReqVO updateReqVO) {
        // 1. 校验存在、带版本号、内容
        validatePrintExists(updateReqVO.getId());
        if (updateReqVO.getVersion() == null) {
            throw exception(AJ_PRINT_VERSION_CONFLICT);
        }
        String content = AjPrintContentValidator.validateAndNormalize(updateReqVO.getContent());

        // 2. 带乐观锁更新：编码创建后不可改；updateById 跳过 null 字段，备注用空串覆盖才能清除
        AjPrintDO updateObj = BeanUtils.toBean(updateReqVO, AjPrintDO.class, o -> o.setCode(null)
                .setContent(content).setRemark(StrUtil.nullToEmpty(updateReqVO.getRemark())));
        if (printMapper.updateById(updateObj) == 0) {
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

        // 2. 复制：编号、版本号、审计字段由插入重新生成；内容同样规范化，不带上旧的外层键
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

}

package cn.iocoder.yudao.module.report.service.ajreport.report;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dashboard.AjDashboardDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dashboard.AjDashboardWidgetDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel.AjExcelDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dashboard.AjDashboardMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.dashboard.AjDashboardWidgetMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.excel.AjExcelMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.LogRecordConstants.*;

/**
 * AJ 报表目录 Service 实现类，移植自 AJ-Report 的 ReportServiceImpl
 *
 * 与源的差异：
 * 1. 删除报表为逻辑删除；连带删除该报表编码的大屏、Excel 内容和全部分享记录，防止同编码重建后旧内容、旧分享指向新报表
 *    （大屏、组件、Excel、分享均为逻辑删除，与报表在同一事务）TODO @AI：这个关系大么？
 * 2. 编码唯一由应用层校验，不依赖数据库唯一索引 TODO @AI：去掉；
 * 3. 修改带乐观锁；编码、类型不可修改 TODO @AI：aj 可以改类型？
 * 4. 下载次数在数据库里原子加一，不走乐观锁（源为读后改，且第一次下载不计数）
 *
 * @author 芋道源码
 */
@Service
@Validated
public class AjReportServiceImpl implements AjReportService {

    // TODO @AI：跨模块，必须使用对方的 service 噢。。。
    @Resource
    private AjReportMapper reportMapper;
    @Resource
    private AjDashboardMapper dashboardMapper;
    @Resource
    private AjDashboardWidgetMapper dashboardWidgetMapper;
    @Resource
    private AjExcelMapper excelMapper;
    @Resource
    private AjShareMapper shareMapper;

    @Override
    @LogRecord(type = AJ_REPORT_TYPE, subType = AJ_REPORT_CREATE_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_REPORT_CREATE_SUCCESS)
    public Long createReport(AjReportSaveReqVO createReqVO) {
        // 1. 校验类型支持、编码唯一
        AjReportTypeEnum type = validateType(createReqVO.getType());
        validateReportCodeUnique(createReqVO.getCode());

        // 2. 插入报表
        // TODO @AI：beanutils tobean；其它类似也检查下；
        // TODO @AI：去掉 ObjUtil.defaultIfNull(；前端必须传递状态！其它类似于也看看噢；
        AjReportDO report = new AjReportDO()
                .setName(createReqVO.getName()).setCode(createReqVO.getCode())
                .setGroupName(createReqVO.getGroupName()).setType(type.getType())
                .setPicUrl(createReqVO.getPicUrl()).setDescription(createReqVO.getDescription())
                .setAuthor(createReqVO.getAuthor()).setDownloadCount(0L)
                .setStatus(ObjUtil.defaultIfNull(createReqVO.getStatus(), CommonStatusEnum.ENABLE.getStatus()));
        reportMapper.insert(report);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", report);
        return report.getId();
    }

    @Override
    @LogRecord(type = AJ_REPORT_TYPE, subType = AJ_REPORT_UPDATE_SUB_TYPE, bizNo = "{{#updateReqVO.id}}",
            success = AJ_REPORT_UPDATE_SUCCESS)
    public void updateReport(AjReportSaveReqVO updateReqVO) {
        // 1. 校验存在、版本号必填；编码、类型不可修改
        AjReportDO oldReport = validateReportExists(updateReqVO.getId());
        if (updateReqVO.getVersion() == null) {
            throw exception(AJ_REPORT_VERSION_REQUIRED);
        }
        if (ObjUtil.notEqual(oldReport.getCode(), updateReqVO.getCode())
                || ObjUtil.notEqual(oldReport.getType(), updateReqVO.getType())) {
            throw exception(AJ_REPORT_IMMUTABLE);
        }

        // 2. 更新报表：带乐观锁，版本号不一致时不更新
        // TODO @AI：beanutils 噢；
        AjReportDO updateObj = new AjReportDO()
                .setName(updateReqVO.getName())
                .setGroupName(StrUtil.nullToEmpty(updateReqVO.getGroupName()))
                .setPicUrl(StrUtil.nullToEmpty(updateReqVO.getPicUrl()))
                .setDescription(StrUtil.nullToEmpty(updateReqVO.getDescription()))
                .setAuthor(StrUtil.nullToEmpty(updateReqVO.getAuthor()))
                .setStatus(updateReqVO.getStatus()) // 为空则不修改
                .setId(oldReport.getId())
                .setVersion(updateReqVO.getVersion());
        if (reportMapper.updateById(updateObj) == 0) {
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", oldReport.setName(updateReqVO.getName()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_REPORT_TYPE, subType = AJ_REPORT_DELETE_SUB_TYPE, bizNo = "{{#id}}",
            success = AJ_REPORT_DELETE_SUCCESS)
    public void deleteReport(Long id) {
        // 1. 校验存在
        AjReportDO report = validateReportExists(id);

        // 2.1 删除报表内容
        deleteContent(report);
        // 2.2 删除分享：与源不同，连带逻辑删除该编码的全部分享，防止同编码重建后旧分享、旧令牌指向新报表
        shareMapper.deleteByReportCode(report.getCode());
        // 2.3 删除报表（逻辑删除）
        reportMapper.deleteById(id);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", report);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReportList(List<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        ids.forEach(id -> getSelf().deleteReport(id));
    }

    // TODO @AI：这个放在尾部，其它也是看看噢。
    private AjReportServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

    /**
     * 按类型删除报表的内容：大屏主表与组件，或 Excel 内容
     *
     * 大屏主表、组件、Excel 内容均为逻辑删除，同编码重建后读不到旧内容
     */
    private void deleteContent(AjReportDO report) {
        AjReportTypeEnum type = AjReportTypeEnum.of(report.getType());
        if (type == AjReportTypeEnum.SCREEN) {
            dashboardMapper.deleteByReportCode(report.getCode());
            dashboardWidgetMapper.deleteByReportCode(report.getCode());
        } else if (type == AjReportTypeEnum.EXCEL) {
            excelMapper.deleteByReportCode(report.getCode());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_REPORT_TYPE, subType = AJ_REPORT_COPY_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_REPORT_COPY_SUCCESS)
    public Long copyReport(AjReportCopyReqVO copyReqVO) {
        // 1. 校验源报表存在、新编码唯一
        AjReportDO source = validateReportExists(copyReqVO.getId());
        validateReportCodeUnique(copyReqVO.getCode());

        // 2.1 复制报表：只复制业务字段（含下载次数、状态，与一期一致）；编号、版本号、审计字段由新增重新生成
        // TODO @AI：beanutils；其它类似 DO 创建的，也没用这个，也处理下噢；
        AjReportDO copy = new AjReportDO()
                .setName(copyReqVO.getName()).setCode(copyReqVO.getCode())
                .setGroupName(source.getGroupName()).setType(source.getType())
                .setPicUrl(source.getPicUrl()).setDescription(source.getDescription())
                .setAuthor(source.getAuthor()).setDownloadCount(source.getDownloadCount())
                .setStatus(source.getStatus());
        reportMapper.insert(copy);
        // 2.2 复制报表内容
        String sourceCode = source.getCode();
        String copyCode = copy.getCode();
        AjReportTypeEnum type = AjReportTypeEnum.of(source.getType());
        if (type == AjReportTypeEnum.SCREEN) {
            // 大屏、组件：只复制业务字段；编号、版本号、审计字段由新增重新生成
            AjDashboardDO dashboard = dashboardMapper.selectByReportCode(sourceCode);
            if (dashboard != null) {
                // TODO @AI：beanutils；其它类似 DO 创建的，也没用这个，也处理下噢；
                dashboardMapper.insert(new AjDashboardDO().setReportCode(copyCode).setTitle(dashboard.getTitle())
                        .setWidth(dashboard.getWidth()).setHeight(dashboard.getHeight())
                        .setBackgroundColor(dashboard.getBackgroundColor()).setBackgroundImageUrl(dashboard.getBackgroundImageUrl())
                        .setPresetLine(dashboard.getPresetLine()).setRefreshSeconds(dashboard.getRefreshSeconds()));
            }
            // TODO @AI：beanutils；其它类似 DO 创建的，也没用这个，也处理下噢；
            List<AjDashboardWidgetDO> widgetCopies = convertList(dashboardWidgetMapper.selectListByReportCode(sourceCode),
                    widget -> new AjDashboardWidgetDO().setReportCode(copyCode).setType(widget.getType())
                            .setSetup(widget.getSetup()).setData(widget.getData()).setCollapse(widget.getCollapse())
                            .setPosition(widget.getPosition()).setOptions(widget.getOptions())
                            .setSort(widget.getSort()));
            // TODO @AI：CollUtil 判断空；
            if (!widgetCopies.isEmpty()) {
                dashboardWidgetMapper.insertBatch(widgetCopies);
            }
        } else if (type == AjReportTypeEnum.EXCEL) {
            // Excel：只复制业务字段；编号、版本号、审计字段由新增重新生成
            // TODO @AI：beanutils；其它类似 DO 创建的，也没用这个，也处理下噢；
            AjExcelDO excel = excelMapper.selectByReportCode(sourceCode);
            if (excel != null) {
                excelMapper.insert(new AjExcelDO().setReportCode(copyCode).setSetCodes(excel.getSetCodes())
                        .setSetParam(excel.getSetParam()).setContent(excel.getContent()));
            }
        }

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", copy);
        LogRecordContext.putVariable("sourceReportCode", sourceCode);
        return copy.getId();
    }

    private AjReportDO validateReportExists(Long id) {
        AjReportDO report = id == null ? null : reportMapper.selectById(id);
        if (report == null) {
            throw exception(AJ_REPORT_NOT_EXISTS);
        }
        return report;
    }

    private void validateReportCodeUnique(String reportCode) {
        if (reportMapper.selectByCode(reportCode) != null) {
            throw exception(AJ_REPORT_CODE_DUPLICATE);
        }
    }

    private static AjReportTypeEnum validateType(String reportType) {
        AjReportTypeEnum type = AjReportTypeEnum.of(reportType);
        if (type == null) {
            throw exception(AJ_REPORT_TYPE_NOT_SUPPORTED, StrUtil.maxLength(reportType, 20));
        }
        return type;
    }

    @Override
    public AjReportDO getReport(Long id) {
        return reportMapper.selectById(id);
    }

    @Override
    public AjReportDO getReportByCode(String reportCode) {
        return StrUtil.isEmpty(reportCode) ? null : reportMapper.selectByCode(reportCode);
    }

    @Override
    public PageResult<AjReportDO> getReportPage(AjReportPageReqVO pageReqVO) {
        return reportMapper.selectPage(pageReqVO);
    }

    @Override
    public void increaseDownloadCount(String reportCode) {
        reportMapper.increaseDownloadCount(reportCode);
    }

}

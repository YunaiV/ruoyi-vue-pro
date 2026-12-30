package cn.iocoder.yudao.module.exam.controller.admin.bank;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.document.ExamBankDocumentPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.document.ExamBankDocumentRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.document.ExamBankDocumentSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDocumentDO;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankDocumentService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.util.ExamBankDocumentUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - EXAM 题库参考资料")
@RestController
@RequestMapping("/exam/bank-document")
@Validated
public class ExamBankDocumentController {

    @Resource
    private ExamBankDocumentService bankDocumentService;
    @Resource
    private ExamBankService bankService;

    @PostMapping("/create")
    @Operation(summary = "新增参考资料")
    @PreAuthorize("@ss.hasPermission('exam:bank-document:create')")
    @ApiAccessLog(requestEnable = false) // 正文较长，不记录请求参数
    public CommonResult<Long> createDocument(@Valid @RequestBody ExamBankDocumentSaveReqVO createReqVO) {
        return success(bankDocumentService.createDocument(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新参考资料")
    @PreAuthorize("@ss.hasPermission('exam:bank-document:update')")
    @ApiAccessLog(requestEnable = false) // 正文较长，不记录请求参数
    public CommonResult<Boolean> updateDocument(@Valid @RequestBody ExamBankDocumentSaveReqVO updateReqVO) {
        bankDocumentService.updateDocument(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除参考资料")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:bank-document:delete')")
    public CommonResult<Boolean> deleteDocument(@RequestParam("id") Long id) {
        bankDocumentService.deleteDocument(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询参考资料")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:bank-document:query')")
    public CommonResult<ExamBankDocumentRespVO> getDocument(@RequestParam("id") Long id) {
        ExamBankDocumentDO document = bankDocumentService.getDocument(id);
        return success(buildDocument(document));
    }

    @GetMapping("/page")
    @Operation(summary = "查询参考资料分页", description = "不返回完整正文，只返回摘要与命中关键词的片段")
    @PreAuthorize("@ss.hasPermission('exam:bank-document:query')")
    public CommonResult<PageResult<ExamBankDocumentRespVO>> getDocumentPage(@Valid ExamBankDocumentPageReqVO pageReqVO) {
        PageResult<ExamBankDocumentDO> pageResult = bankDocumentService.getDocumentPage(pageReqVO);
        return success(new PageResult<>(buildDocumentList(pageResult.getList(), pageReqVO.getKeyword()),
                pageResult.getTotal()));
    }

    @PostMapping("/extract-text")
    @Operation(summary = "提取文件的文本", description = "支持 txt、md、pdf、docx，只返回文本，不保存文件")
    @Parameter(name = "file", description = "文件", required = true)
    @PreAuthorize("@ss.hasAnyPermissions('exam:bank-document:create', 'exam:bank-document:update')")
    public CommonResult<String> extractDocumentText(@RequestParam("file") MultipartFile file) throws IOException {
        return success(bankDocumentService.extractDocumentText(file.getOriginalFilename(), file.getBytes()));
    }

    // ========== VO 拼装 ==========

    private ExamBankDocumentRespVO buildDocument(ExamBankDocumentDO document) {
        if (document == null) {
            return null;
        }
        ExamBankDocumentRespVO respVO = buildDocumentList(Collections.singletonList(document), null).get(0);
        respVO.setContent(document.getContent());
        return respVO;
    }

    /**
     * 构建参考资料列表：不返回完整正文，避免响应过大
     */
    private List<ExamBankDocumentRespVO> buildDocumentList(List<ExamBankDocumentDO> list, String keyword) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ExamBankDO> bankMap = bankService.getBankMap(convertSet(list, ExamBankDocumentDO::getBankId));
        return BeanUtils.toBean(list, ExamBankDocumentRespVO.class, document -> {
            MapUtils.findAndThen(bankMap, document.getBankId(), bank -> document.setBankName(bank.getName()));
            document.setContentLength(StrUtil.length(document.getContent()))
                    .setSummary(ExamBankDocumentUtils.buildSummary(document.getContent()))
                    .setSnippets(ExamBankDocumentUtils.buildSnippets(document.getContent(), keyword))
                    .setContent(null);
        });
    }

}

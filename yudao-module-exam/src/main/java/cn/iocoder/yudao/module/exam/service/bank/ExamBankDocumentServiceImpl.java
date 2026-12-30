package cn.iocoder.yudao.module.exam.service.bank;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.file.FileNameUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.document.ExamBankDocumentPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.document.ExamBankDocumentSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDocumentDO;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankDocumentMapper;
import cn.iocoder.yudao.module.exam.util.ExamBankDocumentUtils;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;

/**
 * 题库参考资料 Service 实现类
 *
 * 刷题时查阅参考资料，需要校验题库对本人开放，并且只返回启用的参考资料
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class ExamBankDocumentServiceImpl implements ExamBankDocumentService {

    /**
     * 提取文本的文件大小上限，单位：MB
     */
    // TODO @AI：这个先不要限制噢。agents md 加下，非必要不加限制先把。。。
    private static final int EXTRACT_FILE_MAX_SIZE = 10;

    @Resource
    private ExamBankDocumentMapper bankDocumentMapper;

    @Resource
    private ExamBankService bankService;

    @Override
    public Long createDocument(ExamBankDocumentSaveReqVO createReqVO) {
        // 校验题库存在
        validateBankExists(createReqVO.getBankId());

        // 插入
        ExamBankDocumentDO document = BeanUtils.toBean(createReqVO, ExamBankDocumentDO.class);
        bankDocumentMapper.insert(document);
        return document.getId();
    }

    @Override
    public void updateDocument(ExamBankDocumentSaveReqVO updateReqVO) {
        // 校验存在
        validateDocumentExists(updateReqVO.getId());
        // 校验题库存在
        validateBankExists(updateReqVO.getBankId());

        // 更新
        ExamBankDocumentDO updateObj = BeanUtils.toBean(updateReqVO, ExamBankDocumentDO.class);
        bankDocumentMapper.updateForSave(updateObj);
    }

    @Override
    public void deleteDocument(Long id) {
        // 校验存在
        validateDocumentExists(id);

        // 删除
        bankDocumentMapper.deleteById(id);
    }

    /**
     * 校验参考资料存在
     *
     * @param id 参考资料编号
     */
    @VisibleForTesting
    void validateDocumentExists(Long id) {
        if (bankDocumentMapper.selectById(id) == null) {
            throw exception(BANK_DOCUMENT_NOT_EXISTS);
        }
    }

    /**
     * 校验题库存在；停用的题库也可以维护参考资料
     *
     * @param bankId 题库编号
     */
    @VisibleForTesting
    void validateBankExists(Long bankId) {
        ExamBankDO bank = bankService.getBank(bankId);
        if (bank == null) {
            throw exception(BANK_NOT_EXISTS);
        }
    }

    @Override
    public ExamBankDocumentDO getDocument(Long id) {
        return bankDocumentMapper.selectById(id);
    }

    @Override
    public PageResult<ExamBankDocumentDO> getDocumentPage(ExamBankDocumentPageReqVO pageReqVO) {
        return bankDocumentMapper.selectPage(pageReqVO);
    }

    @Override
    public List<ExamBankDocumentDO> getPracticeDocumentList(Long bankId, String keyword, Long userId) {
        // 校验题库对本人开放刷题
        bankService.validateBankPractice(bankId, userId);

        // TODO @AI：这里要注释一下；不然有个单独的空行很怪；
        return bankDocumentMapper.selectListByBankIdAndStatusAndKeyword(
                bankId, CommonStatusEnum.ENABLE.getStatus(), keyword);
    }

    @Override
    public Long getDocumentCountByBankId(Long bankId) {
        return bankDocumentMapper.selectCountByBankId(bankId);
    }

    @Override
    public Map<Long, Long> getDocumentCountMapByBankIds(Collection<Long> bankIds) {
        if (CollUtil.isEmpty(bankIds)) {
            return Collections.emptyMap();
        }
        return bankDocumentMapper.selectCountMapByBankIds(bankIds, null);
    }

    @Override
    public Map<Long, Long> getEnableDocumentCountMapByBankIds(Collection<Long> bankIds) {
        if (CollUtil.isEmpty(bankIds)) {
            return Collections.emptyMap();
        }
        return bankDocumentMapper.selectCountMapByBankIds(bankIds, CommonStatusEnum.ENABLE.getStatus());
    }

    @Override
    public String extractDocumentText(String fileName, byte[] bytes) {
        // 1.1 校验文件类型
        String fileType = StrUtil.nullToEmpty(FileNameUtil.extName(fileName)).toLowerCase();
        if (!ExamBankDocumentUtils.EXTRACT_FILE_TYPES.contains(fileType)) {
            throw exception(BANK_DOCUMENT_FILE_TYPE_INVALID, String.join("、", ExamBankDocumentUtils.EXTRACT_FILE_TYPES));
        }
        // 1.2 校验文件大小
        if (bytes.length > EXTRACT_FILE_MAX_SIZE * 1024 * 1024) {
            throw exception(BANK_DOCUMENT_FILE_SIZE_EXCEED, EXTRACT_FILE_MAX_SIZE);
        }

        // 2. 提取文本
        String text;
        try {
            text = ExamBankDocumentUtils.extractText(fileType, bytes);
        } catch (Exception ex) {
            log.warn("[extractDocumentText][文件({}) 解析失败]", fileName, ex);
            throw exception(BANK_DOCUMENT_FILE_INVALID);
        }
        if (StrUtil.isBlank(text)) {
            throw exception(BANK_DOCUMENT_TEXT_EMPTY);
        }
        return text;
    }

}

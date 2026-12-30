package cn.iocoder.yudao.module.exam.service.bank;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.document.ExamBankDocumentPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.document.ExamBankDocumentSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDocumentDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 题库参考资料 Service 接口
 *
 * @author 芋道源码
 */
public interface ExamBankDocumentService {

    /**
     * 新增参考资料
     *
     * @param createReqVO 新增信息
     * @return 编号
     */
    Long createDocument(@Valid ExamBankDocumentSaveReqVO createReqVO);

    /**
     * 更新参考资料
     *
     * @param updateReqVO 更新信息
     */
    void updateDocument(@Valid ExamBankDocumentSaveReqVO updateReqVO);

    /**
     * 删除参考资料
     *
     * @param id 编号
     */
    void deleteDocument(Long id);

    /**
     * 查询参考资料
     *
     * @param id 编号
     * @return 参考资料
     */
    ExamBankDocumentDO getDocument(Long id);

    /**
     * 查询参考资料分页
     *
     * @param pageReqVO 分页查询
     * @return 参考资料分页
     */
    PageResult<ExamBankDocumentDO> getDocumentPage(ExamBankDocumentPageReqVO pageReqVO);

    /**
     * 查询用户刷题时可以查阅的参考资料列表
     *
     * @param bankId 题库编号
     * @param keyword 关键词，匹配标题或正文；为空时返回全部
     * @param userId 用户编号
     * @return 启用的参考资料列表
     */
    List<ExamBankDocumentDO> getPracticeDocumentList(Long bankId, String keyword, Long userId);

    /**
     * 查询题库的参考资料数量，包含停用的参考资料
     *
     * @param bankId 题库编号
     * @return 参考资料数量
     */
    Long getDocumentCountByBankId(Long bankId);

    /**
     * 查询题库的参考资料数量，包含停用的参考资料
     *
     * @param bankIds 题库编号数组
     * @return 题库编号与参考资料数量的映射
     */
    Map<Long, Long> getDocumentCountMapByBankIds(Collection<Long> bankIds);

    /**
     * 查询题库启用的参考资料数量
     *
     * @param bankIds 题库编号数组
     * @return 题库编号与启用的参考资料数量的映射
     */
    Map<Long, Long> getEnableDocumentCountMapByBankIds(Collection<Long> bankIds);

    /**
     * 提取文件的文本，用于填写参考资料的正文
     *
     * @param fileName 文件名，按扩展名识别类型；支持 txt、md、pdf、docx
     * @param bytes 文件内容
     * @return 纯文本；超过正文的最大长度时截断
     */
    String extractDocumentText(String fileName, byte[] bytes);

}

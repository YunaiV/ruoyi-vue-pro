package cn.iocoder.yudao.module.exam.service.bank;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.ExamBankPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.ExamBankSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 考试题库 Service 接口
 *
 * @author 芋道源码
 */
public interface ExamBankService {

    /**
     * 新增题库，包含刷题配置
     *
     * @param createReqVO 新增信息
     * @return 编号
     */
    Long createBank(@Valid ExamBankSaveReqVO createReqVO);

    /**
     * 更新题库，包含刷题配置
     *
     * @param updateReqVO 更新信息
     */
    void updateBank(@Valid ExamBankSaveReqVO updateReqVO);

    /**
     * 删除题库
     *
     * @param id 编号
     */
    void deleteBank(Long id);

    /**
     * 校验题库存在且启用
     *
     * @param id 编号
     * @return 题库
     */
    ExamBankDO validateBank(Long id);

    /**
     * 校验用户可以在题库中刷题
     *
     * @param id 编号
     * @param userId 用户编号
     * @return 题库
     */
    ExamBankDO validateBankPractice(Long id, Long userId);

    /**
     * 查询题库
     *
     * @param id 编号
     * @return 题库
     */
    ExamBankDO getBank(Long id);

    /**
     * 查询题库分页
     *
     * @param pageReqVO 分页查询
     * @return 题库分页
     */
    PageResult<ExamBankDO> getBankPage(ExamBankPageReqVO pageReqVO);

    /**
     * 查询启用的题库列表
     *
     * @return 题库列表
     */
    List<ExamBankDO> getEnableBankList();

    /**
     * 查询题库精简列表
     *
     * @param status 状态；为空时返回启用与停用的题库，用于表单回显停用的历史题库
     * @return 题库列表
     */
    List<ExamBankDO> getSimpleBankList(Integer status);

    /**
     * 查询用户可以刷题的题库列表
     *
     * @param userId 用户编号
     * @return 题库列表
     */
    List<ExamBankDO> getPracticeBankList(Long userId);

    /**
     * 查询题库列表
     *
     * @param ids 编号数组
     * @return 题库列表
     */
    List<ExamBankDO> getBankList(Collection<Long> ids);

    /**
     * 查询题库 Map
     *
     * @param ids 编号数组
     * @return 题库 Map
     */
    default Map<Long, ExamBankDO> getBankMap(Collection<Long> ids) {
        return convertMap(getBankList(ids), ExamBankDO::getId);
    }

    /**
     * 查询分类下的题库数量
     *
     * @param categoryIds 分类编号数组
     * @return 分类编号与题库数量的映射
     */
    Map<Long, Long> getBankCountMapByCategoryIds(Collection<Long> categoryIds);

}

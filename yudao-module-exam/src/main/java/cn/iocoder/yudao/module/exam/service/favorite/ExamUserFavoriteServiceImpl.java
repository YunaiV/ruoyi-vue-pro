package cn.iocoder.yudao.module.exam.service.favorite;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.module.exam.dal.dataobject.favorite.ExamUserFavoriteDO;
import cn.iocoder.yudao.module.exam.dal.mysql.favorite.ExamUserFavoriteMapper;
import cn.iocoder.yudao.module.exam.enums.favorite.ExamFavoriteBizTypeEnum;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * 用户收藏 Service 实现类
 *
 * 取消收藏时逻辑删除，再次收藏时新增记录，因此记录的编号顺序就是收藏顺序
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ExamUserFavoriteServiceImpl implements ExamUserFavoriteService {

    @Resource
    private ExamUserFavoriteMapper userFavoriteMapper;

    @Resource
    private ExamExaminationService examService;
    @Resource
    private ExamCandidateService candidateService;
    @Resource
    private ExamBankService bankService;

    @Override
    public void updateFavorite(Long userId, Integer bizType, Long bizId, Boolean favorite) {
        // 情况一：取消收藏；不校验业务状态，允许清理已归档、已关闭的旧收藏
        if (!favorite) {
            userFavoriteMapper.deleteByUserIdAndBizTypeAndBizId(userId, bizType, bizId);
            return;
        }

        // 情况二：收藏
        // 1. 校验业务对本人开放
        validateFavoriteBiz(userId, bizType, bizId);
        // 2. 已收藏时，保留原来的收藏时间
        ExamUserFavoriteDO userFavorite = userFavoriteMapper.selectByUserIdAndBizTypeAndBizId(userId, bizType, bizId);
        if (userFavorite != null) {
            return;
        }
        // 3. 插入
        ExamUserFavoriteDO createObj = new ExamUserFavoriteDO().setUserId(userId).setBizType(bizType).setBizId(bizId);
        userFavoriteMapper.insert(createObj);
    }

    /**
     * 校验业务可以被用户收藏：考试需要已发布或已归档，且本人是考生；题库需要对本人开放刷题
     *
     * @param userId 用户编号
     * @param bizType 业务类型
     * @param bizId 业务编号
     */
    @VisibleForTesting
    void validateFavoriteBiz(Long userId, Integer bizType, Long bizId) {
        if (ObjUtil.equal(bizType, ExamFavoriteBizTypeEnum.EXAM.getType())) {
            examService.validateExamReleased(bizId);
            candidateService.validateCandidate(bizId, userId);
        } else if (ObjUtil.equal(bizType, ExamFavoriteBizTypeEnum.BANK.getType())) {
            bankService.validateBankPractice(bizId, userId);
        } else {
            throw new IllegalArgumentException("未知的收藏业务类型：" + bizType);
        }
    }

    @Override
    public List<Long> getFavoriteBizIds(Long userId, Integer bizType) {
        List<ExamUserFavoriteDO> list = userFavoriteMapper.selectListByUserIdAndBizType(userId, bizType);
        return CollUtil.distinct(convertList(list, ExamUserFavoriteDO::getBizId));
    }

    @Override
    public Map<Long, Long> getFavoriteCountMap(Integer bizType, Collection<Long> bizIds) {
        if (CollUtil.isEmpty(bizIds)) {
            return Collections.emptyMap();
        }
        return userFavoriteMapper.selectUserCountMapGroupByBizId(bizType, bizIds);
    }

    @Override
    public Map<Long, Long> getFavoriteCountMapByBizType(Integer bizType) {
        return userFavoriteMapper.selectUserCountMapGroupByBizId(bizType, null);
    }

}

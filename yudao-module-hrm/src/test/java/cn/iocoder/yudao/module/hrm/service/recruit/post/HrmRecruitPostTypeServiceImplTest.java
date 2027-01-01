package cn.iocoder.yudao.module.hrm.service.recruit.post;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.collection.ArrayUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.hrm.dal.dataobject.recruit.post.HrmRecruitPostTypeDO;
import cn.iocoder.yudao.module.hrm.dal.mysql.recruit.post.HrmRecruitPostTypeMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.util.HashSet;
import java.util.List;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.*;
import static cn.iocoder.yudao.module.hrm.enums.ErrorCodeConstants.RECRUIT_POST_TYPE_DISABLED;
import static cn.iocoder.yudao.module.hrm.enums.ErrorCodeConstants.RECRUIT_POST_TYPE_NOT_EXISTS;
import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link HrmRecruitPostTypeServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(HrmRecruitPostTypeServiceImpl.class)
public class HrmRecruitPostTypeServiceImplTest extends BaseDbUnitTest {

    @Resource
    private HrmRecruitPostTypeServiceImpl recruitPostTypeService;

    @Resource
    private HrmRecruitPostTypeMapper recruitPostTypeMapper;

    @Test
    public void testValidateRecruitPostTypeExistsAndEnable_null() {
        // 调用，并断言：编号为空时跳过校验
        assertDoesNotThrow(() -> recruitPostTypeService.validateRecruitPostTypeExistsAndEnable(null));
    }

    @Test
    public void testValidateRecruitPostTypeExistsAndEnable_success() {
        // mock 数据
        HrmRecruitPostTypeDO dbPostType = randomRecruitPostTypeDO(o -> o
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));
        recruitPostTypeMapper.insert(dbPostType);

        // 调用，并断言
        assertDoesNotThrow(() -> recruitPostTypeService.validateRecruitPostTypeExistsAndEnable(dbPostType.getId()));
    }

    @Test
    public void testValidateRecruitPostTypeExistsAndEnable_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> recruitPostTypeService.validateRecruitPostTypeExistsAndEnable(id),
                RECRUIT_POST_TYPE_NOT_EXISTS);
    }

    @Test
    public void testValidateRecruitPostTypeExistsAndEnable_disabled() {
        // mock 数据
        HrmRecruitPostTypeDO dbPostType = randomRecruitPostTypeDO(o -> o
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));
        recruitPostTypeMapper.insert(dbPostType);

        // 调用，并断言异常
        assertServiceException(() -> recruitPostTypeService.validateRecruitPostTypeExistsAndEnable(dbPostType.getId()),
                RECRUIT_POST_TYPE_DISABLED);
    }

    @Test
    public void testGetRecruitPostTypeList() {
        // mock 数据
        HrmRecruitPostTypeDO secondPostType = randomRecruitPostTypeDO(o -> o
                .setSort(20).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        recruitPostTypeMapper.insert(secondPostType);
        HrmRecruitPostTypeDO firstPostType = randomRecruitPostTypeDO(o -> o
                .setSort(10).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        recruitPostTypeMapper.insert(firstPostType);
        // 测试 status 不匹配
        recruitPostTypeMapper.insert(randomRecruitPostTypeDO(o -> o
                .setSort(1).setStatus(CommonStatusEnum.DISABLE.getStatus())));

        // 调用
        List<HrmRecruitPostTypeDO> postTypes = recruitPostTypeService.getRecruitPostTypeList(
                CommonStatusEnum.ENABLE.getStatus());
        // 断言
        assertEquals(asList(firstPostType.getId(), secondPostType.getId()),
                convertList(postTypes, HrmRecruitPostTypeDO::getId));
    }

    @Test
    public void testGetRecruitPostTypeList_ids() {
        // mock 数据
        HrmRecruitPostTypeDO firstPostType = randomRecruitPostTypeDO();
        recruitPostTypeMapper.insert(firstPostType);
        HrmRecruitPostTypeDO secondPostType = randomRecruitPostTypeDO();
        recruitPostTypeMapper.insert(secondPostType);
        // 测试 id 不匹配
        recruitPostTypeMapper.insert(randomRecruitPostTypeDO());
        // 准备参数
        List<Long> ids = asList(firstPostType.getId(), secondPostType.getId());

        // 调用
        List<HrmRecruitPostTypeDO> postTypes = recruitPostTypeService.getRecruitPostTypeList(ids);
        // 断言
        assertEquals(2, postTypes.size());
        assertEquals(new HashSet<>(ids), convertSet(postTypes, HrmRecruitPostTypeDO::getId));
    }

    @Test
    public void testGetRecruitPostTypeList_emptyIds() {
        // 调用
        List<HrmRecruitPostTypeDO> postTypes = recruitPostTypeService.getRecruitPostTypeList(emptyList());
        // 断言
        assertTrue(postTypes.isEmpty());
    }

    @SafeVarargs
    private static HrmRecruitPostTypeDO randomRecruitPostTypeDO(
            Consumer<HrmRecruitPostTypeDO>... consumers) {
        Consumer<HrmRecruitPostTypeDO> consumer = o -> o.setName(randomString()).setParentId(0L)
                .setSort(randomInteger()).setStatus(randomCommonStatus());
        return randomPojo(HrmRecruitPostTypeDO.class, ArrayUtils.append(consumer, consumers));
    }

}

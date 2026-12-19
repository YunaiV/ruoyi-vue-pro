package cn.iocoder.yudao.module.member.service.signin;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.member.controller.admin.signin.vo.config.MemberSignInConfigSaveReqVO;
import cn.iocoder.yudao.module.member.dal.dataobject.signin.MemberSignInConfigDO;
import cn.iocoder.yudao.module.member.dal.mysql.signin.MemberSignInConfigMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.SIGN_IN_CONFIG_EXISTS;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.SIGN_IN_CONFIG_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link MemberSignInConfigServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(MemberSignInConfigServiceImpl.class)
public class MemberSignInConfigServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MemberSignInConfigServiceImpl signInConfigService;

    @Resource
    private MemberSignInConfigMapper signInConfigMapper;

    @Test
    public void testCreateSignInConfig_success() {
        // 准备参数（带上编号，创建时不使用）
        MemberSignInConfigSaveReqVO reqVO = new MemberSignInConfigSaveReqVO().setId(1024L);
        reqVO.setDay(3).setPoint(30).setExperience(3).setStatus(CommonStatusEnum.ENABLE.getStatus());

        // 调用
        Long id = signInConfigService.createSignInConfig(reqVO);
        // 断言
        assertNotNull(id);
        assertNotEquals(reqVO.getId(), id);
        assertPojoEquals(reqVO, signInConfigMapper.selectById(id), "id");
    }

    @Test
    public void testCreateSignInConfig_dayExists() {
        // mock 数据（第 3 天已经有规则）
        insertConfig(3, CommonStatusEnum.ENABLE.getStatus());
        // 准备参数
        MemberSignInConfigSaveReqVO reqVO = new MemberSignInConfigSaveReqVO();
        reqVO.setDay(3).setPoint(50).setExperience(5).setStatus(CommonStatusEnum.ENABLE.getStatus());

        // 调用，并断言异常
        assertServiceException(() -> signInConfigService.createSignInConfig(reqVO), SIGN_IN_CONFIG_EXISTS);
        // 断言：没有新增规则
        assertEquals(1, signInConfigMapper.selectCount());
    }

    @Test
    public void testUpdateSignInConfig_sameDay() {
        // mock 数据
        MemberSignInConfigDO dbConfig = insertConfig(3, CommonStatusEnum.ENABLE.getStatus());
        // 准备参数（天数不变，改奖励和状态）
        MemberSignInConfigSaveReqVO reqVO = new MemberSignInConfigSaveReqVO().setId(dbConfig.getId());
        reqVO.setDay(3).setPoint(50).setExperience(5).setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用
        signInConfigService.updateSignInConfig(reqVO);
        // 断言：天数是自己的，不算重复，更新成功
        assertPojoEquals(reqVO, signInConfigMapper.selectById(dbConfig.getId()));
    }

    @Test
    public void testUpdateSignInConfig_dayUsedByOther() {
        // mock 数据（第 2 天、第 3 天各有一条规则）
        MemberSignInConfigDO dbConfig = insertConfig(2, CommonStatusEnum.ENABLE.getStatus());
        insertConfig(3, CommonStatusEnum.ENABLE.getStatus());
        // 准备参数（把第 2 天的规则改成第 3 天）
        MemberSignInConfigSaveReqVO reqVO = new MemberSignInConfigSaveReqVO().setId(dbConfig.getId());
        reqVO.setDay(3).setPoint(50).setExperience(5).setStatus(CommonStatusEnum.ENABLE.getStatus());

        // 调用，并断言异常
        assertServiceException(() -> signInConfigService.updateSignInConfig(reqVO), SIGN_IN_CONFIG_EXISTS);
        // 断言：规则没有被修改
        MemberSignInConfigDO config = signInConfigMapper.selectById(dbConfig.getId());
        assertEquals(2, config.getDay());
        assertEquals(20, config.getPoint());
    }

    @Test
    public void testUpdateSignInConfig_notExists() {
        // 准备参数
        MemberSignInConfigSaveReqVO reqVO = new MemberSignInConfigSaveReqVO().setId(1024L);
        reqVO.setDay(3).setPoint(50).setExperience(5).setStatus(CommonStatusEnum.ENABLE.getStatus());

        // 调用，并断言异常
        assertServiceException(() -> signInConfigService.updateSignInConfig(reqVO), SIGN_IN_CONFIG_NOT_EXISTS);
    }

    @Test
    public void testDeleteSignInConfig_success() {
        // mock 数据
        MemberSignInConfigDO dbConfig = insertConfig(3, CommonStatusEnum.ENABLE.getStatus());
        MemberSignInConfigDO otherConfig = insertConfig(4, CommonStatusEnum.ENABLE.getStatus());

        // 调用
        signInConfigService.deleteSignInConfig(dbConfig.getId());
        // 断言：只删除这一条
        assertNull(signInConfigMapper.selectById(dbConfig.getId()));
        assertNotNull(signInConfigMapper.selectById(otherConfig.getId()));
    }

    @Test
    public void testDeleteSignInConfig_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> signInConfigService.deleteSignInConfig(1024L), SIGN_IN_CONFIG_NOT_EXISTS);
    }

    @Test
    public void testGetSignInConfigList() {
        // mock 数据（乱序插入，其中第 2 天的规则已关闭）
        insertConfig(3, CommonStatusEnum.ENABLE.getStatus());
        insertConfig(1, CommonStatusEnum.ENABLE.getStatus());
        insertConfig(2, CommonStatusEnum.DISABLE.getStatus());

        // 调用：全部规则
        List<MemberSignInConfigDO> list = signInConfigService.getSignInConfigList();
        // 断言：按签到天数升序
        assertEquals(Arrays.asList(1, 2, 3), convertList(list, MemberSignInConfigDO::getDay));

        // 调用：只要开启的规则
        list = signInConfigService.getSignInConfigListByStatus(CommonStatusEnum.ENABLE.getStatus());
        // 断言：不包含已关闭的，按签到天数升序
        assertEquals(Arrays.asList(1, 3), convertList(list, MemberSignInConfigDO::getDay));
    }

    // ========== 私有方法 ==========

    private MemberSignInConfigDO insertConfig(Integer day, Integer status) {
        MemberSignInConfigDO config = new MemberSignInConfigDO().setDay(day).setPoint(day * 10).setExperience(day)
                .setStatus(status);
        signInConfigMapper.insert(config);
        return config;
    }

}

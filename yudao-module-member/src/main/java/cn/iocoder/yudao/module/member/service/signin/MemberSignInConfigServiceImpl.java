package cn.iocoder.yudao.module.member.service.signin;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.member.controller.admin.signin.vo.config.MemberSignInConfigSaveReqVO;
import cn.iocoder.yudao.module.member.dal.dataobject.signin.MemberSignInConfigDO;
import cn.iocoder.yudao.module.member.dal.mysql.signin.MemberSignInConfigMapper;
import com.google.common.annotations.VisibleForTesting;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import jakarta.annotation.Resource;
import java.util.Comparator;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.SIGN_IN_CONFIG_EXISTS;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.SIGN_IN_CONFIG_NOT_EXISTS;

/**
 * 签到规则 Service 实现类
 *
 * @author QingX
 */
@Service
@Validated
public class MemberSignInConfigServiceImpl implements MemberSignInConfigService {

    @Resource
    private MemberSignInConfigMapper memberSignInConfigMapper;

    @Override
    public Long createSignInConfig(MemberSignInConfigSaveReqVO createReqVO) {
        // 校验签到天数唯一
        validateSignInConfigDayUnique(createReqVO.getDay(), null);

        // 插入（创建时不接受指定编号）
        MemberSignInConfigDO signInConfig = BeanUtils.toBean(createReqVO, MemberSignInConfigDO.class).setId(null);
        memberSignInConfigMapper.insert(signInConfig);
        // 返回
        return signInConfig.getId();
    }

    @Override
    public void updateSignInConfig(MemberSignInConfigSaveReqVO updateReqVO) {
        // 校验存在
        if (updateReqVO.getId() == null) {
            throw invalidParamException("规则自增主键不能为空");
        }
        validateSignInConfigExists(updateReqVO.getId());
        // 校验签到天数唯一
        validateSignInConfigDayUnique(updateReqVO.getDay(), updateReqVO.getId());

        // 更新
        MemberSignInConfigDO updateObj = BeanUtils.toBean(updateReqVO, MemberSignInConfigDO.class);
        memberSignInConfigMapper.updateById(updateObj);
    }

    @Override
    public void deleteSignInConfig(Long id) {
        // 校验存在
        validateSignInConfigExists(id);
        // 删除
        memberSignInConfigMapper.deleteById(id);
    }

    /**
     * 校验签到规则存在
     */
    @VisibleForTesting
    void validateSignInConfigExists(Long id) {
        if (memberSignInConfigMapper.selectById(id) == null) {
            throw exception(SIGN_IN_CONFIG_NOT_EXISTS);
        }
    }

    /**
     * 校验签到天数没有被其它规则使用
     *
     * @param day 天
     * @param id  编号，只有更新的时候会传递
     */
    @VisibleForTesting
    void validateSignInConfigDayUnique(Integer day, Long id) {
        MemberSignInConfigDO config = memberSignInConfigMapper.selectByDay(day);
        if (config == null) {
            return;
        }
        // id 为空表示新增；id 非空时，天数属于其它规则才算重复
        if (ObjUtil.notEqual(config.getId(), id)) {
            throw exception(SIGN_IN_CONFIG_EXISTS);
        }
    }

    @Override
    public MemberSignInConfigDO getSignInConfig(Long id) {
        return memberSignInConfigMapper.selectById(id);
    }

    @Override
    public List<MemberSignInConfigDO> getSignInConfigList() {
        List<MemberSignInConfigDO> list = memberSignInConfigMapper.selectList();
        list.sort(Comparator.comparing(MemberSignInConfigDO::getDay));
        return list;
    }

    @Override
    public List<MemberSignInConfigDO> getSignInConfigListByStatus(Integer status) {
        List<MemberSignInConfigDO> list = memberSignInConfigMapper.selectListByStatus(status);
        list.sort(Comparator.comparing(MemberSignInConfigDO::getDay));
        return list;
    }

}

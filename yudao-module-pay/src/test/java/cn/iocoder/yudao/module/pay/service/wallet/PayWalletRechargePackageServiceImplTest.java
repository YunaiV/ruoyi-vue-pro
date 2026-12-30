package cn.iocoder.yudao.module.pay.service.wallet;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.pay.controller.admin.wallet.vo.rechargepackage.WalletRechargePackageSaveReqVO;
import cn.iocoder.yudao.module.pay.dal.dataobject.wallet.PayWalletRechargePackageDO;
import cn.iocoder.yudao.module.pay.dal.mysql.wallet.PayWalletRechargePackageMapper;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link PayWalletRechargePackageServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(PayWalletRechargePackageServiceImpl.class)
public class PayWalletRechargePackageServiceImplTest extends BaseDbUnitTest {

    @Resource
    private PayWalletRechargePackageServiceImpl walletRechargePackageService;

    @Resource
    private PayWalletRechargePackageMapper walletRechargePackageMapper;

    @Test
    public void testCreateWalletRechargePackage_success() {
        // 准备参数
        WalletRechargePackageSaveReqVO reqVO = new WalletRechargePackageSaveReqVO().setName("充 100 送 10")
                .setPayPrice(10000).setBonusPrice(1000).setStatus(CommonStatusEnum.ENABLE.getStatus().byteValue());

        // 调用
        Long id = walletRechargePackageService.createWalletRechargePackage(reqVO);
        // 断言
        PayWalletRechargePackageDO rechargePackage = walletRechargePackageMapper.selectById(id);
        assertEquals("充 100 送 10", rechargePackage.getName());
        assertEquals(10000, rechargePackage.getPayPrice());
        assertEquals(1000, rechargePackage.getBonusPrice());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), rechargePackage.getStatus());
    }

    @Test
    public void testCreateWalletRechargePackage_validateFail() {
        // 准备参数：必填字段为空
        WalletRechargePackageSaveReqVO reqVO = new WalletRechargePackageSaveReqVO();
        // mock 方法：参数校验由 Spring 代理触发
        MethodValidationPostProcessor processor = new MethodValidationPostProcessor();
        processor.setValidator(Validation.buildDefaultValidatorFactory().getValidator());
        processor.afterPropertiesSet();
        PayWalletRechargePackageService proxyService = (PayWalletRechargePackageService) processor
                .postProcessAfterInitialization(new PayWalletRechargePackageServiceImpl(), "walletRechargePackageService");

        // 调用，并断言异常
        assertThrows(ConstraintViolationException.class, () -> proxyService.createWalletRechargePackage(reqVO));
        // 断言：没有新增
        assertEquals(0, walletRechargePackageMapper.selectCount());
    }

}

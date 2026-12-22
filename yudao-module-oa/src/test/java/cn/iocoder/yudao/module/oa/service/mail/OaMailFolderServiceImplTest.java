package cn.iocoder.yudao.module.oa.service.mail;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.oa.dal.dataobject.mail.OaMailFolderDO;
import cn.iocoder.yudao.module.oa.dal.mysql.mail.OaMailFolderMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.oa.enums.ErrorCodeConstants.MAIL_FOLDER_NOT_AVAILABLE;

/**
 * {@link OaMailFolderServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(OaMailFolderServiceImpl.class)
public class OaMailFolderServiceImplTest extends BaseDbUnitTest {

    @Resource
    private OaMailFolderServiceImpl mailFolderService;

    @Resource
    private OaMailFolderMapper mailFolderMapper;

    @Test
    public void testValidateMailFolder_notExists() {
        // mock 数据：其它文件夹存在，不影响按编号判定
        OaMailFolderDO folder = randomMailFolderDO(1L);
        mailFolderMapper.insert(folder);
        // 准备参数
        Long id = folder.getId() + 1;

        // 调用，并断言异常
        assertServiceException(() -> mailFolderService.validateMailFolder(id, 1L), MAIL_FOLDER_NOT_AVAILABLE);
    }

    @Test
    public void testValidateMailFolder_notAvailable() {
        // mock 数据：远端已移除的文件夹
        OaMailFolderDO folder = randomMailFolderDO(1L).setAvailable(false);
        mailFolderMapper.insert(folder);

        // 调用，并断言异常
        assertServiceException(() -> mailFolderService.validateMailFolder(folder.getId(), 1L), MAIL_FOLDER_NOT_AVAILABLE);
    }

    @Test
    public void testValidateMailFolder_otherAccount() {
        // mock 数据：可用但属于账号 2
        OaMailFolderDO folder = randomMailFolderDO(2L);
        mailFolderMapper.insert(folder);

        // 调用，并断言异常
        assertServiceException(() -> mailFolderService.validateMailFolder(folder.getId(), 1L), MAIL_FOLDER_NOT_AVAILABLE);
    }

    @Test
    public void testValidateMailFolder_success() {
        // mock 数据
        OaMailFolderDO folder = randomMailFolderDO(1L);
        mailFolderMapper.insert(folder);

        // 调用
        OaMailFolderDO result = mailFolderService.validateMailFolder(folder.getId(), 1L);
        // 断言
        assertPojoEquals(folder, result, "createTime", "updateTime", "creator", "updater", "deleted");
    }

    /**
     * 构造可用的测试文件夹。
     *
     * @param accountId 邮箱账号编号
     * @return 未入库的测试对象
     */
    private static OaMailFolderDO randomMailFolderDO(Long accountId) {
        return randomPojo(OaMailFolderDO.class, folder -> folder.setId(null).setAccountId(accountId)
                .setName("INBOX").setType("INBOX").setUidValidity(100L).setSyncTime(null).setAvailable(true));
    }

}

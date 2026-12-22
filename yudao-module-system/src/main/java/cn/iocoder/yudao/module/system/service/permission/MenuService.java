package cn.iocoder.yudao.module.system.service.permission;

import cn.iocoder.yudao.module.system.controller.admin.permission.vo.menu.MenuListReqVO;
import cn.iocoder.yudao.module.system.controller.admin.permission.vo.menu.MenuSaveReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.MenuDO;

import java.util.Collection;
import java.util.List;

/**
 * 菜单 Service 接口
 *
 * @author 芋道源码
 */
public interface MenuService {

    /**
     * 新增菜单
     *
     * @param createReqVO 菜单信息
     * @return 菜单编号
     */
    Long createMenu(MenuSaveReqVO createReqVO);

    /**
     * 更新菜单
     *
     * @param updateReqVO 菜单信息
     */
    void updateMenu(MenuSaveReqVO updateReqVO);

    /**
     * 删除菜单
     *
     * @param id 菜单编号
     */
    void deleteMenu(Long id);

    /**
     * 批量删除菜单
     *
     * @param ids 菜单编号数组
     */
    void deleteMenuList(List<Long> ids);

    /**
     * 查询全部菜单列表
     *
     * @return 菜单列表
     */
    List<MenuDO> getMenuList();

    /**
     * 查询符合条件的菜单列表，并按租户套餐过滤
     * 超级管理员或当前租户为系统租户时，不按租户套餐过滤
     *
     * @param reqVO 筛选条件请求 VO
     * @return 菜单列表
     */
    List<MenuDO> getMenuListByTenant(MenuListReqVO reqVO);

    /**
     * 过滤掉关闭的菜单及其子菜单
     *
     * @param menus 菜单列表
     * @return 过滤后的菜单列表
     */
    List<MenuDO> filterDisableMenus(List<MenuDO> menus);

    /**
     * 查询符合条件的菜单列表
     *
     * @param reqVO 筛选条件请求 VO
     * @return 菜单列表
     */
    List<MenuDO> getMenuList(MenuListReqVO reqVO);

    /**
     * 查询权限对应的菜单编号列表，从缓存中
     *
     * @param permission 权限标识
     * @return 菜单编号列表
     */
    List<Long> getMenuIdListByPermissionFromCache(String permission);

    /**
     * 查询菜单
     *
     * @param id 菜单编号
     * @return 菜单
     */
    MenuDO getMenu(Long id);

    /**
     * 按编号查询菜单列表
     *
     * @param ids 菜单编号数组
     * @return 菜单列表
     */
    List<MenuDO> getMenuList(Collection<Long> ids);

}

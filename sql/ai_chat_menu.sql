-- AI 对话菜单(parent_id 需按实际主菜单 ID 调整,这里挂在"系统工具"下,若不存在改成 0 顶级)
-- 执行前先查: SELECT menu_id FROM sys_menu WHERE menu_name='系统工具';
INSERT INTO sys_menu (menu_name, parent_id, order_num, url, menu_type, visible, perms, icon, create_by, create_time)
VALUES ('AI 对话', 0, 50, '/ai/chat', 'C', '0', 'ai:chat:view', 'fa fa-comments', 'admin', sysdate());

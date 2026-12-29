package com.campus.access.common;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 功能权限目录（菜单级 + 按钮级），用于角色权限配置与前端菜单/按钮控制。
 */
public class PermCatalog {

    private static final Map<String, List<String[]>> GROUPS = new LinkedHashMap<>();

    static {
        GROUPS.put("工作台", groups(
                item("dashboard:view", "通行概览", "MENU")));
        GROUPS.put("通行记录", groups(
                item("record:view", "通行记录查询", "MENU"),
                item("record:export", "查询结果导出", "BUTTON"),
                item("record:plan", "常用查询方案", "BUTTON"),
                item("trace:view", "人员轨迹查询", "MENU")));
        GROUPS.put("数据接入", groups(
                item("ingest:view", "数据接入中心", "MENU"),
                item("ingest:edit", "导入/认领/对账操作", "BUTTON")));
        GROUPS.put("异常识别", groups(
                item("anomaly:view", "异常待办", "MENU"),
                item("anomaly:handle", "异常处置", "BUTTON"),
                item("anomaly:rule", "异常规则配置", "MENU"),
                item("anomaly:watch", "关注名单管理", "MENU")));
        GROUPS.put("统计分析", groups(
                item("stats:view", "统计分析", "MENU"),
                item("stats:export", "报表导出与定时汇总", "BUTTON")));
        GROUPS.put("基础信息", groups(
                item("base:point", "院系与门禁点位", "MENU"),
                item("base:point:edit", "院系/校区/楼宇/点位维护", "BUTTON"),
                item("base:device", "门禁设备台账", "MENU"),
                item("base:device:edit", "设备维护", "BUTTON"),
                item("base:person", "人员信息管理", "MENU"),
                item("base:person:edit", "人员新增/编辑", "BUTTON"),
                item("base:person:import", "人员批量导入", "BUTTON"),
                item("base:person:export", "人员导出", "BUTTON"),
                item("base:dict", "数据字典与参数", "MENU"),
                item("base:dict:edit", "字典/参数维护", "BUTTON")));
        GROUPS.put("系统管理", groups(
                item("system:user", "用户管理", "MENU"),
                item("system:user:edit", "用户维护/状态/重置口令", "BUTTON"),
                item("system:role", "角色权限配置", "MENU"),
                item("system:role:edit", "角色维护", "BUTTON"),
                item("system:log", "操作与登录日志", "MENU"),
                item("system:log:export", "日志导出", "BUTTON"),
                item("export:audit", "导出审计", "MENU")));
    }

    private static String[] item(String code, String label, String type) {
        return new String[]{code, label, type};
    }

    private static List<String[]> groups(String[]... items) {
        return Arrays.asList(items);
    }

    public static List<Map<String, Object>> tree() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map.Entry<String, List<String[]>> e : GROUPS.entrySet()) {
            Map<String, Object> g = new LinkedHashMap<>();
            g.put("group", e.getKey());
            List<Map<String, String>> items = new ArrayList<>();
            for (String[] arr : e.getValue()) {
                Map<String, String> m = new LinkedHashMap<>();
                m.put("code", arr[0]);
                m.put("label", arr[1]);
                m.put("type", arr[2]);
                items.add(m);
            }
            g.put("items", items);
            list.add(g);
        }
        return list;
    }

    public static Set<String> allCodes() {
        Set<String> set = new HashSet<>();
        for (List<String[]> list : GROUPS.values()) {
            for (String[] arr : list) {
                set.add(arr[0]);
            }
        }
        return set;
    }
}

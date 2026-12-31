package com.campus.access.service;

import com.campus.access.common.BusinessException;
import com.campus.access.common.MaskUtil;
import com.campus.access.dto.RecordVO;
import com.campus.access.entity.Person;
import com.campus.access.security.AuthContext;
import com.campus.access.security.UserSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 功能权限之外的数据范围（全校/本院系）与脱敏控制。
 */
@Component
@RequiredArgsConstructor
public class AccessGuard {

    private final OperationLogService operationLogService;

    public UserSession current() {
        UserSession s = AuthContext.get();
        if (s == null) {
            throw new BusinessException(401, "未登录或会话已超时");
        }
        return s;
    }

    /** 请求条件中的院系若超出账号数据范围，拒绝并留痕 */
    public void requireDept(Long requestedDeptId, String action) {
        UserSession s = current();
        if (s.isAllScope()) {
            return;
        }
        if (s.getDeptId() == null) {
            deny(s, action, "账号未配置所属院系，数据范围为受限");
        }
        if (requestedDeptId != null && !requestedDeptId.equals(s.getDeptId())) {
            deny(s, action, "请求院系ID=" + requestedDeptId + "，账号仅可访问本院系(ID=" + s.getDeptId() + ")");
        }
    }

    /** 返回实际生效的院系过滤条件：受限账号强制为本院系 */
    public Long effectiveDeptId(Long requestedDeptId, String action) {
        requireDept(requestedDeptId, action);
        UserSession s = current();
        if (s.isAllScope()) {
            return requestedDeptId;
        }
        if (s.getDeptId() == null) {
            deny(s, action, "账号未配置所属院系");
        }
        return s.getDeptId();
    }

    /** 校验单条人员/记录所属院系是否在账号数据范围内 */
    public void requireDeptAccess(Long deptId, String action) {
        UserSession s = current();
        if (s.isAllScope()) {
            return;
        }
        if (deptId == null || !deptId.equals(s.getDeptId())) {
            deny(s, action, "目标数据所属院系ID=" + deptId + "，账号仅可访问本院系(ID=" + s.getDeptId() + ")");
        }
    }

    public void deny(UserSession s, String action, String detail) {
        operationLogService.log("AUTH", "数据范围",
                "越权访问：" + action + "；" + detail + "；账号=" + s.getUsername(), "DENIED");
        throw new BusinessException(403, "超出数据范围：仅可访问本院系数据");
    }

    public void maskRecord(RecordVO vo) {
        UserSession s = current();
        if (s.isMaskEnabled() && vo != null) {
            String rawIdCard = vo.getIdCard();
            String pn = vo.getPersonNo();
            if (pn != null && ((rawIdCard != null && rawIdCard.equals(pn)) || MaskUtil.looksIdCard(pn))) {
                vo.setPersonNo(MaskUtil.mask(pn));
            }
            if (MaskUtil.looksIdCard(vo.getPersonKey())) {
                vo.setPersonKey(MaskUtil.mask(vo.getPersonKey()));
            }
            vo.setIdCard(MaskUtil.mask(rawIdCard));
            vo.setPhone(MaskUtil.mask(vo.getPhone()));
        }
    }

    public void maskPerson(Person p) {
        UserSession s = current();
        if (s.isMaskEnabled() && p != null) {
            String rawIdCard = p.getIdCard();
            if (rawIdCard != null && rawIdCard.equals(p.getPersonNo())) {
                p.setPersonNo(MaskUtil.mask(rawIdCard));
            }
            p.setIdCard(MaskUtil.mask(rawIdCard));
            p.setPhone(MaskUtil.mask(p.getPhone()));
        }
    }
}

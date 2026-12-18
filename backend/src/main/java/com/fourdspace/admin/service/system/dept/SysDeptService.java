package com.fourdspace.admin.service.system.dept;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fourdspace.admin.common.constant.DataSourceNames;
import com.fourdspace.admin.common.constant.DeptConstants;
import com.fourdspace.admin.common.exception.BusinessException;
import com.fourdspace.admin.dto.system.dept.DeptRequest;
import com.fourdspace.admin.entity.system.dept.SysDept;
import com.fourdspace.admin.entity.system.user.SysUser;
import com.fourdspace.admin.mapper.system.dept.SysDeptMapper;
import com.fourdspace.admin.mapper.system.user.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 系统部门业务：树形结构维护、部门编码唯一、移动防环与子树路径维护。
 *
 * @author 4dspace
 */
@Service
@DS(DataSourceNames.MASTER)
@RequiredArgsConstructor
public class SysDeptService {

    private final SysDeptMapper deptMapper;
    private final SysUserMapper userMapper;

    public List<SysDept> tree() {
        return buildTree(listAll());
    }

    public List<SysDept> options() {
        return listAll();
    }

    public List<SysDept> listAll() {
        return deptMapper.selectList(Wrappers.<SysDept>lambdaQuery()
                .orderByAsc(SysDept::getSortOrder).orderByAsc(SysDept::getId));
    }

    public Map<Long, SysDept> mapById() {
        Map<Long, SysDept> result = new HashMap<>();
        for (SysDept dept : listAll()) {
            result.put(dept.getId(), dept);
        }
        return result;
    }

    public Map<String, SysDept> mapByCodeLowercase() {
        Map<String, SysDept> result = new HashMap<>();
        for (SysDept dept : listAll()) {
            if (dept.getDeptCode() != null) {
                result.put(dept.getDeptCode().toLowerCase(Locale.ROOT), dept);
            }
        }
        return result;
    }

    /**
     * 查询部门自身及全部下级部门 ID。
     */
    public Set<Long> descendantIds(long deptId) {
        requireDept(deptId);
        Set<Long> ids = new HashSet<>();
        ids.add(deptId);
        String token = "," + deptId + ",";
        for (SysDept dept : listAll()) {
            if (dept.getAncestors() != null && dept.getAncestors().contains(token)) {
                ids.add(dept.getId());
            }
        }
        return ids;
    }

    /**
     * 校验用户分配目标部门：允许为 null（不分配部门）；部门必须存在且启用。
     * 用户已属于该部门时允许保留禁用部门。
     */
    public SysDept requireAssignableDept(Long deptId, Long currentDeptId) {
        if (deptId == null) {
            return null;
        }
        SysDept dept = requireDept(deptId);
        boolean keepsDisabled = Objects.equals(deptId, currentDeptId);
        if (!Objects.equals(dept.getStatus(), DeptConstants.STATUS_ENABLED) && !keepsDisabled) {
            throw new BusinessException("部门已禁用，不能分配用户");
        }
        return dept;
    }

    public SysDept requireDept(long id) {
        SysDept dept = deptMapper.selectById(id);
        if (dept == null) {
            throw new BusinessException("部门不存在或已删除");
        }
        return dept;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean create(DeptRequest request) {
        long parentId = normalizeParentId(request.parentId());
        String ancestors;
        if (parentId == DeptConstants.ROOT_PARENT_ID) {
            if (request.status() == DeptConstants.STATUS_DISABLED) {
                throw new BusinessException("根部门不能禁用");
            }
            ancestors = DeptConstants.ROOT_ANCESTORS;
        } else {
            SysDept parent = requireEnabledParent(parentId);
            ancestors = parent.getAncestors() + parent.getId() + ",";
        }
        ensureCodeAvailable(request.deptCode(), null);
        SysDept dept = new SysDept();
        dept.setParentId(parentId);
        dept.setDeptCode(request.deptCode().trim());
        dept.setDeptName(request.deptName().trim());
        dept.setDeptNameEn(trimToEmpty(request.deptNameEn()));
        dept.setSortOrder(request.sortOrder());
        dept.setStatus(request.status());
        dept.setRemark(trimToEmpty(request.remark()));
        dept.setAncestors(ancestors);
        dept.setVersion(0);
        try {
            return deptMapper.insert(dept) == 1;
        } catch (DuplicateKeyException e) {
            throw new BusinessException("部门编码已存在");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean update(DeptRequest request) {
        if (request.id() == null) {
            throw new BusinessException("部门 ID 不能为空");
        }
        SysDept existing = requireDept(request.id());
        if (request.version() == null || !Objects.equals(existing.getVersion(), request.version())) {
            throw new BusinessException("数据已变更，请刷新后重试");
        }
        long parentId = normalizeParentId(request.parentId());
        boolean isRoot = Objects.equals(existing.getParentId(), DeptConstants.ROOT_PARENT_ID);
        boolean parentChanged = !Objects.equals(existing.getParentId(), parentId);
        String newAncestors;
        if (isRoot) {
            if (parentChanged) {
                throw new BusinessException("根部门不能移动到其他部门下");
            }
            if (request.status() == DeptConstants.STATUS_DISABLED) {
                throw new BusinessException("根部门不能禁用");
            }
            newAncestors = existing.getAncestors();
        } else if (parentId == DeptConstants.ROOT_PARENT_ID) {
            if (request.status() == DeptConstants.STATUS_DISABLED) {
                throw new BusinessException("根部门不能禁用");
            }
            newAncestors = DeptConstants.ROOT_ANCESTORS;
        } else {
            if (parentId == existing.getId()) {
                throw new BusinessException("不能将部门移动到自身或其下级");
            }
            SysDept parent = requireDept(parentId);
            if (isDescendant(existing.getId(), parent)) {
                throw new BusinessException("不能将部门移动到自身或其下级");
            }
            if (parentChanged) {
                if (!Objects.equals(parent.getStatus(), DeptConstants.STATUS_ENABLED)) {
                    throw new BusinessException("上级部门不存在或已禁用");
                }
            }
            newAncestors = parent.getAncestors() + parent.getId() + ",";
        }
        ensureCodeAvailable(request.deptCode(), existing.getId());

        SysDept changed = new SysDept();
        changed.setId(existing.getId());
        changed.setVersion(existing.getVersion());
        changed.setParentId(parentId);
        changed.setDeptCode(request.deptCode().trim());
        changed.setDeptName(request.deptName().trim());
        changed.setDeptNameEn(trimToEmpty(request.deptNameEn()));
        changed.setSortOrder(request.sortOrder());
        changed.setStatus(request.status());
        changed.setRemark(trimToEmpty(request.remark()));
        changed.setAncestors(newAncestors);
        try {
            if (deptMapper.updateById(changed) != 1) {
                throw new BusinessException("数据已变更，请刷新后重试");
            }
        } catch (DuplicateKeyException e) {
            throw new BusinessException("部门编码已存在");
        }

        if (parentChanged) {
            String oldPrefix = nullToEmpty(existing.getAncestors()) + existing.getId() + ",";
            String newPrefix = newAncestors + existing.getId() + ",";
            if (!oldPrefix.equals(newPrefix)) {
                deptMapper.updateSubtreeAncestors(oldPrefix, newPrefix, oldPrefix.length() + 1);
            }
        }
        return true;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean remove(long id) {
        SysDept existing = requireDept(id);
        if (Objects.equals(existing.getParentId(), DeptConstants.ROOT_PARENT_ID)) {
            throw new BusinessException("根部门不能删除");
        }
        Long children = deptMapper.selectCount(Wrappers.<SysDept>lambdaQuery()
                .eq(SysDept::getParentId, id));
        if (children != null && children > 0) {
            throw new BusinessException("请先删除下级部门");
        }
        Long users = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getDeptId, id));
        if (users != null && users > 0) {
            throw new BusinessException("该部门下存在用户，无法删除");
        }
        if (deptMapper.deleteById(id) != 1) {
            throw new BusinessException("数据已变更，请刷新后重试");
        }
        return true;
    }

    private SysDept requireEnabledParent(long parentId) {
        SysDept parent = deptMapper.selectById(parentId);
        if (parent == null || !Objects.equals(parent.getStatus(), DeptConstants.STATUS_ENABLED)) {
            throw new BusinessException("上级部门不存在或已禁用");
        }
        return parent;
    }

    private boolean isDescendant(long deptId, SysDept candidate) {
        String token = "," + deptId + ",";
        return candidate.getAncestors() != null && candidate.getAncestors().contains(token);
    }

    private void ensureCodeAvailable(String rawCode, Long excludeId) {
        String code = rawCode == null ? "" : rawCode.trim().toLowerCase(Locale.ROOT);
        Long count = deptMapper.selectCount(Wrappers.<SysDept>lambdaQuery()
                .apply("LOWER(dept_code) = {0}", code)
                .ne(excludeId != null, SysDept::getId, excludeId));
        if (count != null && count > 0) {
            throw new BusinessException("部门编码已存在");
        }
    }

    private static long normalizeParentId(Long parentId) {
        return parentId == null ? DeptConstants.ROOT_PARENT_ID : parentId;
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private List<SysDept> buildTree(List<SysDept> depts) {
        Map<Long, SysDept> index = new LinkedHashMap<>();
        for (SysDept dept : depts) {
            dept.setChildren(null);
            index.put(dept.getId(), dept);
        }
        List<SysDept> roots = new ArrayList<>();
        for (SysDept dept : depts) {
            Long parentId = dept.getParentId() == null ? DeptConstants.ROOT_PARENT_ID : dept.getParentId();
            SysDept parent = parentId == DeptConstants.ROOT_PARENT_ID ? null : index.get(parentId);
            if (parent == null) {
                roots.add(dept);
            } else {
                if (parent.getChildren() == null) {
                    parent.setChildren(new ArrayList<>());
                }
                parent.getChildren().add(dept);
            }
        }
        return roots;
    }
}

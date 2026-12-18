package com.fourdspace.admin.controller.system.dept;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.fourdspace.admin.audit.annotation.OperLog;
import com.fourdspace.admin.audit.annotation.OperType;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.common.constant.DeptConstants;
import com.fourdspace.admin.dto.system.dept.DeptRequest;
import com.fourdspace.admin.entity.system.dept.SysDept;
import com.fourdspace.admin.service.system.dept.SysDeptService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 系统部门管理接口。
 *
 * @author 4dspace
 */
@SaCheckLogin
@Tag(name = "部门管理", description = "组织架构部门树维护")
@RestController
@RequestMapping("/depts")
@RequiredArgsConstructor
public class SysDeptController {

    private final SysDeptService deptService;

    @Operation(summary = "查询部门树")
    @SaCheckPermission(DeptConstants.PERMISSION_LIST)
    @GetMapping("/tree")
    public R<List<SysDept>> tree() {
        return R.ok(deptService.tree());
    }

    @Operation(summary = "查询部门选项（扁平列表）")
    @SaCheckPermission(value = {
            DeptConstants.PERMISSION_LIST,
            DeptConstants.PERMISSION_USER_LIST,
            DeptConstants.PERMISSION_USER_ADD,
            DeptConstants.PERMISSION_USER_UPDATE
    }, mode = SaMode.OR)
    @GetMapping("/options")
    public R<List<SysDept>> options() {
        return R.ok(deptService.options());
    }

    @Operation(summary = "新增部门")
    @SaCheckPermission(DeptConstants.PERMISSION_ADD)
    @OperLog(module = DeptConstants.OPER_LOG_MODULE, action = DeptConstants.OPER_LOG_ACTION_CREATE, type = OperType.CREATE)
    @PostMapping
    public R<Boolean> create(@Valid @RequestBody DeptRequest request) {
        return R.ok(deptService.create(request));
    }

    @Operation(summary = "修改部门")
    @SaCheckPermission(DeptConstants.PERMISSION_UPDATE)
    @OperLog(module = DeptConstants.OPER_LOG_MODULE, action = DeptConstants.OPER_LOG_ACTION_UPDATE, type = OperType.UPDATE)
    @PutMapping
    public R<Boolean> update(@Valid @RequestBody DeptRequest request) {
        return R.ok(deptService.update(request));
    }

    @Operation(summary = "删除部门")
    @SaCheckPermission(DeptConstants.PERMISSION_DELETE)
    @OperLog(module = DeptConstants.OPER_LOG_MODULE, action = DeptConstants.OPER_LOG_ACTION_DELETE, type = OperType.DELETE)
    @DeleteMapping("/{id}")
    public R<Boolean> remove(@PathVariable long id) {
        return R.ok(deptService.remove(id));
    }
}

package com.fourdspace.admin.controller.system.job;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fourdspace.admin.audit.annotation.OperLog;
import com.fourdspace.admin.audit.annotation.OperType;
import com.fourdspace.admin.common.api.R;
import com.fourdspace.admin.dto.system.job.JobHandlerVO;
import com.fourdspace.admin.dto.system.job.JobRequest;
import com.fourdspace.admin.dto.system.job.JobStatusRequest;
import com.fourdspace.admin.entity.system.job.SysJob;
import com.fourdspace.admin.entity.system.job.SysJobLog;
import com.fourdspace.admin.service.system.job.SysJobService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@SaCheckLogin
@Tag(name = "定时任务", description = "动态新增、编辑、启停、立即执行定时任务，并查看执行历史")
@RestController
@RequestMapping("/jobs")
@RequiredArgsConstructor
public class SysJobController {
    private final SysJobService jobService;

    @Operation(summary = "分页查询定时任务")
    @SaCheckPermission("job:list")
    @GetMapping("/page")
    public R<IPage<SysJob>> page(@RequestParam(defaultValue = "1") long current,
                                 @RequestParam(defaultValue = "10") long size,
                                 @RequestParam(required = false) String jobName,
                                 @RequestParam(required = false) Integer status) {
        return R.ok(jobService.page(current, size, jobName, status));
    }

    @Operation(summary = "查询已注册的执行器")
    @SaCheckPermission("job:list")
    @GetMapping("/handlers")
    public R<List<JobHandlerVO>> handlers() {
        return R.ok(jobService.handlers());
    }

    @Operation(summary = "新增定时任务")
    @SaCheckPermission("job:add")
    @OperLog(module = "定时任务", action = "新增定时任务", type = OperType.CREATE)
    @PostMapping
    public R<Boolean> create(@Valid @RequestBody JobRequest request) {
        return R.ok(jobService.createJob(request));
    }

    @Operation(summary = "修改定时任务（实时重排调度）")
    @SaCheckPermission("job:update")
    @OperLog(module = "定时任务", action = "修改定时任务", type = OperType.UPDATE)
    @PutMapping
    public R<Boolean> update(@Valid @RequestBody JobRequest request) {
        return R.ok(jobService.updateJob(request));
    }

    @Operation(summary = "删除定时任务（连同执行历史）")
    @SaCheckPermission("job:delete")
    @OperLog(module = "定时任务", action = "删除定时任务", type = OperType.DELETE)
    @DeleteMapping("/{id}")
    public R<Boolean> remove(@PathVariable long id) {
        return R.ok(jobService.removeJob(id));
    }

    @Operation(summary = "启用或停用定时任务")
    @SaCheckPermission("job:update")
    @OperLog(module = "定时任务", action = "启停定时任务", type = OperType.UPDATE)
    @PutMapping("/{id}/status")
    public R<Boolean> setStatus(@PathVariable long id, @Valid @RequestBody JobStatusRequest request) {
        return R.ok(jobService.setStatus(id, request.status()));
    }

    @Operation(summary = "立即执行一次（异步）")
    @SaCheckPermission("job:run")
    @OperLog(module = "定时任务", action = "立即执行定时任务", type = OperType.OTHER)
    @PostMapping("/{id}/run")
    public R<Boolean> runOnce(@PathVariable long id) {
        return R.ok(jobService.runOnce(id));
    }

    @Operation(summary = "分页查询执行历史")
    @SaCheckPermission("job:list")
    @GetMapping("/{id}/logs")
    public R<IPage<SysJobLog>> logs(@PathVariable long id,
                                    @RequestParam(defaultValue = "1") long current,
                                    @RequestParam(defaultValue = "10") long size) {
        return R.ok(jobService.logs(id, current, size));
    }
}
